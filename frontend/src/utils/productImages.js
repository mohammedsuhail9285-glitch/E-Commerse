export const ALLOWED_IMAGE_MIME_TYPES = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
export const ALLOWED_IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'webp'];
export const MAX_IMAGE_FILE_SIZE_BYTES = 5 * 1024 * 1024;
export const MAX_GALLERY_IMAGES = 10;

export function validateImageFile(file, maxBytes = MAX_IMAGE_FILE_SIZE_BYTES) {
  if (!file) {
    return { valid: false, error: 'Please choose an image file.' };
  }
  if (typeof file.size === 'number' && file.size <= 0) {
    return { valid: false, error: `"${file.name || 'Selected file'}" is empty.` };
  }
  if (typeof file.size === 'number' && file.size > maxBytes) {
    const maxMb = Math.round((maxBytes / (1024 * 1024)) * 10) / 10;
    return {
      valid: false,
      error: `"${file.name || 'Image'}" exceeds the ${maxMb} MB maximum file size limit.`,
    };
  }

  const mime = typeof file.type === 'string' ? file.type.trim().toLowerCase() : '';
  const name = typeof file.name === 'string' ? file.name.trim() : '';
  const ext = name.includes('.') ? name.split('.').pop().toLowerCase() : '';

  const validMime = mime !== '' && ALLOWED_IMAGE_MIME_TYPES.includes(mime);
  const validExt = ext !== '' && ALLOWED_IMAGE_EXTENSIONS.includes(ext);

  if ((mime !== '' && !validMime) || (ext !== '' && !validExt) || (mime === '' && ext === '')) {
    return {
      valid: false,
      error: `"${name || 'Selected file'}" is not a supported image format. Use JPEG, PNG, or WebP.`,
    };
  }

  return { valid: true, error: '' };
}

export function resolveProductGallery(product) {
  if (!product) {
    return [];
  }

  const rawImages = Array.isArray(product.images) ? product.images : [];
  const validGallery = rawImages
    .filter((entry) => entry && typeof entry.imageUrl === 'string' && entry.imageUrl.trim() !== '')
    .map((entry, idx) => ({
      id: entry.id ?? null,
      imageUrl: entry.imageUrl.trim(),
      altText: entry.altText || product.name || 'Product image',
      displayOrder: Number.isInteger(entry.displayOrder) ? entry.displayOrder : idx,
      primary: Boolean(entry.primary),
    }))
    .sort((a, b) => a.displayOrder - b.displayOrder || (a.id ?? 0) - (b.id ?? 0));

  if (validGallery.length > 0) {
    return validGallery;
  }

  const legacyUrl = typeof product.imageUrl === 'string' ? product.imageUrl.trim() : '';
  if (legacyUrl) {
    return [
      {
        id: null,
        imageUrl: legacyUrl,
        altText: product.name || 'Product image',
        displayOrder: 0,
        primary: true,
      },
    ];
  }

  return [];
}

export function resolvePrimaryImageUrl(product) {
  const gallery = resolveProductGallery(product);
  if (gallery.length === 0) {
    return null;
  }
  const primary = gallery.find((item) => item.primary) || gallery[0];
  return primary?.imageUrl || null;
}

const CLOUDINARY_UPLOAD_MARKER = '/image/upload/';

/**
 * Injects non-destructive Cloudinary automatic format/quality/width optimizations on
 * stored `res.cloudinary.com` delivery URLs while leaving all other URLs untouched.
 */
export function optimizeCloudinaryUrl(rawUrl, maxWidth = 800) {
  if (typeof rawUrl !== 'string') {
    return rawUrl;
  }
  const trimmed = rawUrl.trim();
  if (!trimmed.startsWith('https://res.cloudinary.com/')) {
    return trimmed;
  }
  const uploadIdx = trimmed.indexOf(CLOUDINARY_UPLOAD_MARKER);
  if (uploadIdx < 0) {
    return trimmed;
  }
  const afterMarker = trimmed.slice(uploadIdx + CLOUDINARY_UPLOAD_MARKER.length);
  const firstSegment = afterMarker.split('/')[0] || '';
  if (firstSegment.includes(',') || /^(?:w|h|c|f|q)_/.test(firstSegment)) {
    return trimmed;
  }
  const width = Number.isInteger(maxWidth) && maxWidth > 0 ? maxWidth : 800;
  return (
    trimmed.slice(0, uploadIdx + CLOUDINARY_UPLOAD_MARKER.length) +
    `f_auto,q_auto,c_limit,w_${width}/` +
    afterMarker
  );
}
