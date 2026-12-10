/**
 * Synchronizes staged gallery image replacements, deletions, multi-file uploads, ordering,
 * and primary thumbnail selection for a saved product using role-appropriate API handlers.
 */
export async function syncProductGallery(savedProduct, galleryChanges, handlers) {
  const items = Array.isArray(galleryChanges?.items) ? galleryChanges.items : [];
  const removedImageIds = Array.isArray(galleryChanges?.removedImageIds)
    ? galleryChanges.removedImageIds
    : [];

  const {
    replaceImage,
    deleteImage,
    uploadImages,
    reorderImages,
    setPrimaryImage,
  } = handlers;

  let latestProduct = savedProduct;
  const productId = savedProduct.id;

  // 1. Replace existing images that have pending replacement files
  for (const item of items) {
    if (item.kind === 'existing' && item.id != null && item.replacementFile) {
      latestProduct = await replaceImage(productId, item.id, item.replacementFile);
    }
  }

  // 2. Delete removed existing images
  for (const removedId of removedImageIds) {
    latestProduct = await deleteImage(productId, removedId);
  }

  // 3. Collect newly staged uploads (including any replaced legacy image)
  const uploadEntries = [];
  for (const item of items) {
    const pendingFile =
      item.kind === 'staged'
        ? item.file
        : item.kind === 'legacy' && item.replacementFile
          ? item.replacementFile
          : null;
    if (pendingFile) {
      uploadEntries.push({ clientKey: item.clientKey, file: pendingFile });
    }
  }

  const uploadedIdByClientKey = new Map();
  if (uploadEntries.length > 0) {
    const priorIds = new Set(
      (latestProduct.images || []).filter((img) => img.id != null).map((img) => img.id)
    );
    latestProduct = await uploadImages(
      productId,
      uploadEntries.map((entry) => entry.file),
      null
    );
    const newlyCreated = (latestProduct.images || []).filter(
      (img) => img.id != null && !priorIds.has(img.id)
    );
    uploadEntries.forEach((entry, index) => {
      if (newlyCreated[index]?.id != null) {
        uploadedIdByClientKey.set(entry.clientKey, newlyCreated[index].id);
      }
    });
  }

  // 4. Resolve ordered DB IDs across existing, uploaded, and materialized legacy items
  const assignedLegacyIds = new Set();
  const resolvedIdByClientKey = new Map();
  const serverImages = latestProduct.images || [];

  for (const item of items) {
    if (item.kind === 'existing' && item.id != null) {
      resolvedIdByClientKey.set(item.clientKey, item.id);
      assignedLegacyIds.add(item.id);
    } else if (uploadedIdByClientKey.has(item.clientKey)) {
      const createdId = uploadedIdByClientKey.get(item.clientKey);
      resolvedIdByClientKey.set(item.clientKey, createdId);
      assignedLegacyIds.add(createdId);
    } else if (item.kind === 'legacy' && !item.replacementFile) {
      const matched = serverImages.find(
        (img) =>
          img.id != null &&
          !assignedLegacyIds.has(img.id) &&
          img.imageUrl === item.previewUrl
      );
      if (matched) {
        resolvedIdByClientKey.set(item.clientKey, matched.id);
        assignedLegacyIds.add(matched.id);
      }
    }
  }

  const orderedIds = items
    .map((item) => resolvedIdByClientKey.get(item.clientKey))
    .filter((id) => id != null);

  if (orderedIds.length > 1) {
    const currentOrder = serverImages.map((img) => img.id).filter((id) => id != null);
    const orderChanged =
      orderedIds.length === currentOrder.length &&
      orderedIds.some((id, idx) => id !== currentOrder[idx]);
    if (orderChanged) {
      latestProduct = await reorderImages(productId, orderedIds);
    }
  }

  // 5. Ensure chosen primary image matches the user's selection
  const desiredPrimaryItem = items.find((item) => item.isPrimary) || items[0];
  const desiredPrimaryId = desiredPrimaryItem
    ? resolvedIdByClientKey.get(desiredPrimaryItem.clientKey)
    : null;

  if (desiredPrimaryId != null) {
    const currentPrimary = (latestProduct.images || []).find((img) => img.primary);
    if (!currentPrimary || currentPrimary.id !== desiredPrimaryId) {
      latestProduct = await setPrimaryImage(productId, desiredPrimaryId);
    }
  }

  return latestProduct;
}
