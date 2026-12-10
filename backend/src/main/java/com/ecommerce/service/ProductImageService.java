package com.ecommerce.service;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.dto.SellerProductResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.ImageFileValidator.ValidatedImage;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import com.ecommerce.service.ProductImagePersistenceService.DeleteResult;
import com.ecommerce.service.ProductImagePersistenceService.ProductSnapshot;
import com.ecommerce.service.ProductImagePersistenceService.ReplaceResult;
import com.ecommerce.service.ProductImagePersistenceService.SellerDeleteResult;
import com.ecommerce.service.ProductImagePersistenceService.SellerReplaceResult;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Coordinates image validation, cloud uploads/cleanups, and database gallery updates with
 * compensating cloud cleanup on upload or persistence failures.
 */
@Service
public class ProductImageService {

    private static final Logger log = LoggerFactory.getLogger(ProductImageService.class);

    private final ProductImagePersistenceService persistenceService;
    private final ImageStorageGateway imageStorageGateway;
    private final ImageFileValidator fileValidator;
    private final int maxImagesPerProduct;

    public ProductImageService(
            ProductImagePersistenceService persistenceService,
            ImageStorageGateway imageStorageGateway,
            ImageFileValidator fileValidator,
            CloudinaryProperties cloudinaryProperties
    ) {
        this.persistenceService = persistenceService;
        this.imageStorageGateway = imageStorageGateway;
        this.fileValidator = fileValidator;
        this.maxImagesPerProduct = cloudinaryProperties.getMaxImagesPerProduct();
    }

    public ProductResponse uploadImages(Long productId, List<MultipartFile> files, Integer primaryIndex) {
        return uploadImagesCore(
                productId,
                files,
                primaryIndex,
                () -> persistenceService.inspectForUpload(productId),
                uploaded -> persistenceService.addUploadedImages(productId, uploaded, primaryIndex)
        );
    }

    public SellerProductResponse uploadImagesForSeller(
            Long productId,
            Long sellerId,
            List<MultipartFile> files,
            Integer primaryIndex
    ) {
        return uploadImagesCore(
                productId,
                files,
                primaryIndex,
                () -> persistenceService.inspectForSellerUpload(productId, sellerId),
                uploaded -> persistenceService.addUploadedImagesForSeller(productId, sellerId, uploaded, primaryIndex)
        );
    }

    public ProductResponse replaceImage(Long productId, Long imageId, MultipartFile file) {
        validatePositiveImageId(imageId);
        persistenceService.verifyImageOwnership(productId, imageId);
        StoredImageResult uploaded = validateAndUploadSingle(productId, file);

        ReplaceResult replaceResult;
        try {
            replaceResult = persistenceService.replaceImage(productId, imageId, uploaded);
        } catch (RuntimeException ex) {
            cleanupPublicIdSafely(uploaded.storagePublicId());
            throw ex;
        }

        cleanupReplacedAssetIfDifferent(replaceResult.replacedPublicId(), uploaded.storagePublicId());
        return replaceResult.product();
    }

    public SellerProductResponse replaceImageForSeller(
            Long productId,
            Long sellerId,
            Long imageId,
            MultipartFile file
    ) {
        validatePositiveImageId(imageId);
        persistenceService.verifySellerImageOwnership(productId, sellerId, imageId);
        StoredImageResult uploaded = validateAndUploadSingle(productId, file);

        SellerReplaceResult replaceResult;
        try {
            replaceResult = persistenceService.replaceImageForSeller(productId, sellerId, imageId, uploaded);
        } catch (RuntimeException ex) {
            cleanupPublicIdSafely(uploaded.storagePublicId());
            throw ex;
        }

        cleanupReplacedAssetIfDifferent(replaceResult.replacedPublicId(), uploaded.storagePublicId());
        return replaceResult.product();
    }

    public ProductResponse setPrimaryImage(Long productId, Long imageId) {
        validatePositiveImageId(imageId);
        return persistenceService.setPrimaryImage(productId, imageId);
    }

    public SellerProductResponse setPrimaryImageForSeller(Long productId, Long sellerId, Long imageId) {
        validatePositiveImageId(imageId);
        return persistenceService.setPrimaryImageForSeller(productId, sellerId, imageId);
    }

    public ProductResponse reorderImages(Long productId, List<Long> imageIds) {
        return persistenceService.reorderImages(productId, imageIds);
    }

    public SellerProductResponse reorderImagesForSeller(Long productId, Long sellerId, List<Long> imageIds) {
        return persistenceService.reorderImagesForSeller(productId, sellerId, imageIds);
    }

    public ProductResponse deleteImage(Long productId, Long imageId) {
        validatePositiveImageId(imageId);
        DeleteResult result = persistenceService.deleteImage(productId, imageId);
        cleanupPublicIdSafely(result.deletedPublicId());
        return result.product();
    }

    public SellerProductResponse deleteImageForSeller(Long productId, Long sellerId, Long imageId) {
        validatePositiveImageId(imageId);
        SellerDeleteResult result = persistenceService.deleteImageForSeller(productId, sellerId, imageId);
        cleanupPublicIdSafely(result.deletedPublicId());
        return result.product();
    }

    private <T> T uploadImagesCore(
            Long productId,
            List<MultipartFile> files,
            Integer primaryIndex,
            java.util.function.Supplier<ProductSnapshot> snapshotSupplier,
            Function<List<StoredImageResult>, T> persistenceStep
    ) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("Please select at least one image file to upload.");
        }
        if (primaryIndex != null && (primaryIndex < 0 || primaryIndex >= files.size())) {
            throw new BadRequestException("Selected primary image index is out of range.");
        }

        ProductSnapshot snapshot = snapshotSupplier.get();
        if (snapshot.existingImageCount() + files.size() > maxImagesPerProduct) {
            throw new BadRequestException(
                    "A product can have at most " + maxImagesPerProduct + " gallery images."
            );
        }

        List<ValidatedImage> validatedFiles = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            validatedFiles.add(fileValidator.validate(file));
        }

        List<StoredImageResult> uploadedAssets = new ArrayList<>(validatedFiles.size());
        try {
            for (ValidatedImage validated : validatedFiles) {
                uploadedAssets.add(imageStorageGateway.uploadProductImage(
                        validated.content(),
                        validated.originalFilename(),
                        validated.contentType(),
                        productId
                ));
            }
            return persistenceStep.apply(uploadedAssets);
        } catch (RuntimeException ex) {
            cleanupUploadedAssetsSafely(uploadedAssets);
            throw ex;
        }
    }

    private StoredImageResult validateAndUploadSingle(Long productId, MultipartFile file) {
        ValidatedImage validated = fileValidator.validate(file);
        return imageStorageGateway.uploadProductImage(
                validated.content(),
                validated.originalFilename(),
                validated.contentType(),
                productId
        );
    }

    private void cleanupReplacedAssetIfDifferent(String oldPublicId, String newPublicId) {
        if (oldPublicId != null && !oldPublicId.equals(newPublicId)) {
            cleanupPublicIdSafely(oldPublicId);
        }
    }

    private static void validatePositiveImageId(Long imageId) {
        if (imageId == null || imageId <= 0) {
            throw new BadRequestException("Image ID must be a positive number.");
        }
    }

    private void cleanupUploadedAssetsSafely(List<StoredImageResult> uploadedAssets) {
        for (StoredImageResult asset : uploadedAssets) {
            cleanupPublicIdSafely(asset.storagePublicId());
        }
    }

    private void cleanupPublicIdSafely(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return;
        }
        try {
            imageStorageGateway.deleteImage(publicId);
        } catch (RuntimeException ex) {
            log.warn("Unable to clean up cloud asset publicId={}: {}", publicId, ex.getMessage());
        }
    }
}
