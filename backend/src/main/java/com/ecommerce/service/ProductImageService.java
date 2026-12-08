package com.ecommerce.service;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.ImageFileValidator.ValidatedImage;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import com.ecommerce.service.ProductImagePersistenceService.DeleteResult;
import com.ecommerce.service.ProductImagePersistenceService.ProductSnapshot;
import com.ecommerce.service.ProductImagePersistenceService.ReplaceResult;
import java.util.ArrayList;
import java.util.List;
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
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("Please select at least one image file to upload.");
        }
        if (primaryIndex != null && (primaryIndex < 0 || primaryIndex >= files.size())) {
            throw new BadRequestException("Selected primary image index is out of range.");
        }

        ProductSnapshot snapshot = persistenceService.inspectForUpload(productId);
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
            return persistenceService.addUploadedImages(productId, uploadedAssets, primaryIndex);
        } catch (RuntimeException ex) {
            cleanupUploadedAssetsSafely(uploadedAssets);
            throw ex;
        }
    }

    public ProductResponse replaceImage(Long productId, Long imageId, MultipartFile file) {
        if (imageId == null || imageId <= 0) {
            throw new BadRequestException("Image ID must be a positive number.");
        }
        persistenceService.verifyImageOwnership(productId, imageId);
        ValidatedImage validated = fileValidator.validate(file);

        StoredImageResult uploaded = imageStorageGateway.uploadProductImage(
                validated.content(),
                validated.originalFilename(),
                validated.contentType(),
                productId
        );

        ReplaceResult replaceResult;
        try {
            replaceResult = persistenceService.replaceImage(productId, imageId, uploaded);
        } catch (RuntimeException ex) {
            cleanupPublicIdSafely(uploaded.storagePublicId());
            throw ex;
        }

        String oldPublicId = replaceResult.replacedPublicId();
        if (oldPublicId != null && !oldPublicId.equals(uploaded.storagePublicId())) {
            cleanupPublicIdSafely(oldPublicId);
        }
        return replaceResult.product();
    }

    public ProductResponse setPrimaryImage(Long productId, Long imageId) {
        if (imageId == null || imageId <= 0) {
            throw new BadRequestException("Image ID must be a positive number.");
        }
        return persistenceService.setPrimaryImage(productId, imageId);
    }

    public ProductResponse reorderImages(Long productId, List<Long> imageIds) {
        return persistenceService.reorderImages(productId, imageIds);
    }

    public ProductResponse deleteImage(Long productId, Long imageId) {
        if (imageId == null || imageId <= 0) {
            throw new BadRequestException("Image ID must be a positive number.");
        }
        DeleteResult result = persistenceService.deleteImage(productId, imageId);
        cleanupPublicIdSafely(result.deletedPublicId());
        return result.product();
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
