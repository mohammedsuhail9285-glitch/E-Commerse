import api from './api.js';
import { extractApiError } from './productService.js';

export { extractApiError };

export const BUSINESS_TYPE_OPTIONS = [
  { value: 'INDIVIDUAL', label: 'Individual / Sole Artisan' },
  { value: 'PROPRIETORSHIP', label: 'Sole Proprietorship' },
  { value: 'PARTNERSHIP', label: 'Partnership Firm' },
  { value: 'LLP', label: 'Limited Liability Partnership (LLP)' },
  { value: 'PRIVATE_LIMITED', label: 'Private Limited Company' },
];

export const KYC_DOCUMENT_TYPES = [
  {
    type: 'PAN_CARD',
    label: 'PAN Card',
    hint: 'Permanent Account Number card of business or proprietor',
    alwaysRequired: true,
    refPlaceholder: 'Optional last 4 chars / reference',
  },
  {
    type: 'BANK_PROOF',
    label: 'Bank Account Verification Proof',
    hint: 'Cancelled cheque, bank passbook front page, or bank statement header',
    alwaysRequired: true,
    refPlaceholder: 'Optional masked account / IFSC ref',
  },
  {
    type: 'BUSINESS_PROOF',
    label: 'Shop / Business Proof',
    hint: 'Udyam registration, local trade license, or commercial address proof',
    alwaysRequired: true,
    refPlaceholder: 'Optional license / certificate ref',
  },
  {
    type: 'GST_CERTIFICATE',
    label: 'GST Registration Certificate',
    hint: 'Required only if GSTIN is provided during onboarding or profile setup',
    alwaysRequired: false,
    refPlaceholder: 'Optional GST certificate reference',
  },
];

export const SELLER_APPROVAL_LABELS = {
  PENDING_APPROVAL: 'Pending Approval',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SUSPENDED: 'Suspended',
};

export const SELLER_APPROVAL_BADGE_CLASSES = {
  PENDING_APPROVAL: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  APPROVED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  REJECTED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  SUSPENDED: 'bg-slate-200 text-slate-800 ring-slate-600/20',
};

export const KYC_STATUS_LABELS = {
  PENDING: 'Pending Review',
  VERIFIED: 'Verified',
  REJECTED: 'Rejected',
};

export const KYC_STATUS_BADGE_CLASSES = {
  PENDING: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  VERIFIED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  REJECTED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
};

export const ALLOWED_KYC_MIME_TYPES = new Set([
  'image/jpeg',
  'image/png',
  'image/webp',
  'application/pdf',
]);

export const MAX_KYC_FILE_BYTES = 5 * 1024 * 1024;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_PATTERN = /^[0-9+\-()\s]{7,20}$/;
const POSTAL_PATTERN = /^[A-Za-z0-9\s-]{4,12}$/;
const PAN_PATTERN = /^[A-Za-z]{5}[0-9]{4}[A-Za-z]$/;
const GSTIN_PATTERN = /^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$/;
const MAX_BCRYPT_BYTES = 72;
const UTF8_ENCODER = new TextEncoder();
const ALLOWED_BUSINESS_VALUES = new Set(BUSINESS_TYPE_OPTIONS.map((item) => item.value));

export function formatSellerApprovalLabel(status) {
  return SELLER_APPROVAL_LABELS[status] || status || 'Unknown';
}

export function getSellerApprovalBadgeClass(status) {
  return SELLER_APPROVAL_BADGE_CLASSES[status] || 'bg-slate-100 text-slate-700 ring-slate-500/20';
}

export function formatKycStatusLabel(status) {
  return KYC_STATUS_LABELS[status] || status || 'Pending';
}

export function getKycStatusBadgeClass(status) {
  return KYC_STATUS_BADGE_CLASSES[status] || 'bg-slate-100 text-slate-700 ring-slate-500/20';
}

export function formatBusinessTypeLabel(value) {
  return BUSINESS_TYPE_OPTIONS.find((item) => item.value === value)?.label || value || 'Not set';
}

function validateSharedProfileFields(values, errors, { requireSupportFields = false } = {}) {
  const ownerName = (values.ownerName || '').trim();
  if (!ownerName) {
    errors.ownerName = 'Owner full name is required.';
  } else if (ownerName.length < 2 || ownerName.length > 120) {
    errors.ownerName = 'Owner name must be between 2 and 120 characters.';
  }

  const shopName = (values.shopName || '').trim();
  if (!shopName) {
    errors.shopName = 'Shop name is required.';
  } else if (shopName.length < 2 || shopName.length > 150) {
    errors.shopName = 'Shop name must be between 2 and 150 characters.';
  }

  const businessName = (values.businessName || '').trim();
  if (!businessName) {
    errors.businessName = 'Legal business name is required.';
  } else if (businessName.length < 2 || businessName.length > 160) {
    errors.businessName = 'Business name must be between 2 and 160 characters.';
  }

  if (!values.businessType || !ALLOWED_BUSINESS_VALUES.has(values.businessType)) {
    errors.businessType = 'Please choose a business type.';
  }

  const supportEmail = (values.supportEmail || '').trim();
  if (requireSupportFields && !supportEmail) {
    errors.supportEmail = 'Support email is required.';
  } else if (supportEmail && !EMAIL_PATTERN.test(supportEmail)) {
    errors.supportEmail = 'Please enter a valid support email address.';
  }

  const supportPhone = (values.supportPhone || '').trim();
  if (requireSupportFields && !supportPhone) {
    errors.supportPhone = 'Support phone is required.';
  } else if (supportPhone) {
    const digits = supportPhone.replace(/\D/g, '').length;
    if (!PHONE_PATTERN.test(supportPhone) || digits < 7) {
      errors.supportPhone = 'Please enter a valid support phone number.';
    }
  }

  const address1 = (values.addressLine1 || '').trim();
  if (!address1) {
    errors.addressLine1 = 'Business address line 1 is required.';
  } else if (address1.length > 200) {
    errors.addressLine1 = 'Address line 1 must not exceed 200 characters.';
  }

  const city = (values.city || '').trim();
  if (!city) {
    errors.city = 'City is required.';
  } else if (city.length > 100) {
    errors.city = 'City must not exceed 100 characters.';
  }

  const state = (values.state || '').trim();
  if (!state) {
    errors.state = 'State is required.';
  } else if (state.length > 100) {
    errors.state = 'State must not exceed 100 characters.';
  }

  const postalCode = (values.postalCode || '').trim();
  if (!postalCode) {
    errors.postalCode = 'Postal code is required.';
  } else if (!POSTAL_PATTERN.test(postalCode)) {
    errors.postalCode = 'Postal code must be 4 to 12 alphanumeric characters.';
  }

  const cities = (values.serviceCities || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
  if (cities.length === 0) {
    errors.serviceCities = 'Specify at least one service city (for example, Pollachi, Coimbatore).';
  }

  const gstin = (values.gstin || '').trim();
  if (gstin && !GSTIN_PATTERN.test(gstin)) {
    errors.gstin = 'Enter a valid 15-character GSTIN or leave blank if unregistered.';
  }
}

export function validateSellerRegisterForm(values = {}) {
  const errors = {};
  validateSharedProfileFields(values, errors, { requireSupportFields: false });

  const email = (values.email || '').trim();
  if (!email) {
    errors.email = 'Account email address is required.';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = 'Please enter a valid email address.';
  }

  const phone = (values.phone || '').trim();
  const phoneDigits = phone.replace(/\D/g, '').length;
  if (!phone) {
    errors.phone = 'Contact phone number is required.';
  } else if (!PHONE_PATTERN.test(phone) || phoneDigits < 7) {
    errors.phone = 'Please enter a valid contact phone number (at least 7 digits).';
  }

  const password = values.password || '';
  if (!password) {
    errors.password = 'Password is required.';
  } else if (password.length < 8) {
    errors.password = 'Password must be at least 8 characters long.';
  } else if (UTF8_ENCODER.encode(password).length > MAX_BCRYPT_BYTES) {
    errors.password = 'Password must not exceed 72 UTF-8 bytes.';
  } else if (password.trim() !== password) {
    errors.password = 'Password must not start or end with spaces.';
  }

  if (values.confirmPassword !== undefined && values.confirmPassword !== password) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  const panNumber = (values.panNumber || '').trim();
  if (!panNumber) {
    errors.panNumber = 'PAN number is required.';
  } else if (!PAN_PATTERN.test(panNumber)) {
    errors.panNumber = 'Enter a valid 10-character Indian PAN (e.g., ABCDE1234F).';
  }

  return errors;
}

export function validateSellerProfileForm(values = {}) {
  const errors = {};
  validateSharedProfileFields(values, errors, { requireSupportFields: true });

  const panNumber = (values.panNumber || '').trim();
  if (panNumber && !PAN_PATTERN.test(panNumber)) {
    errors.panNumber = 'Enter a valid 10-character PAN or leave blank to keep your existing PAN.';
  }

  return errors;
}

export function validateKycFile(file) {
  if (!file) {
    return 'Please select a document file to upload.';
  }
  const type = String(file.type || '').toLowerCase().split(';')[0].trim();
  if (!ALLOWED_KYC_MIME_TYPES.has(type)) {
    return 'Only JPEG, PNG, WebP, or PDF documents are supported for KYC verification.';
  }
  if (typeof file.size === 'number') {
    if (file.size <= 0) {
      return 'Selected KYC file must not be empty.';
    }
    if (file.size > MAX_KYC_FILE_BYTES) {
      return 'KYC file size must not exceed 5 MB.';
    }
  }
  return '';
}

export async function registerSellerAccount(values) {
  const payload = {
    ownerName: values.ownerName.trim(),
    email: values.email.trim(),
    phone: values.phone.trim(),
    password: values.password,
    shopName: values.shopName.trim(),
    businessName: values.businessName.trim(),
    businessType: values.businessType,
    description: (values.description || '').trim() || null,
    supportEmail: (values.supportEmail || '').trim() || values.email.trim(),
    supportPhone: (values.supportPhone || '').trim() || values.phone.trim(),
    addressLine1: values.addressLine1.trim(),
    addressLine2: (values.addressLine2 || '').trim() || null,
    city: values.city.trim(),
    state: values.state.trim(),
    postalCode: values.postalCode.trim().toUpperCase(),
    serviceCities: values.serviceCities.trim(),
    panNumber: values.panNumber.trim().toUpperCase(),
    gstin: (values.gstin || '').trim().toUpperCase() || null,
  };
  const response = await api.post('/seller/register', payload);
  return response.data;
}

export async function fetchMySellerProfile() {
  const response = await api.get('/seller/me');
  return response.data;
}

export async function updateMySellerProfile(values) {
  const payload = {
    ownerName: values.ownerName.trim(),
    shopName: values.shopName.trim(),
    businessName: values.businessName.trim(),
    businessType: values.businessType,
    description: (values.description || '').trim() || null,
    supportEmail: values.supportEmail.trim(),
    supportPhone: values.supportPhone.trim(),
    addressLine1: values.addressLine1.trim(),
    addressLine2: (values.addressLine2 || '').trim() || null,
    city: values.city.trim(),
    state: values.state.trim(),
    postalCode: values.postalCode.trim().toUpperCase(),
    serviceCities: values.serviceCities.trim(),
    panNumber: (values.panNumber || '').trim().toUpperCase() || null,
    gstin: (values.gstin || '').trim().toUpperCase() || null,
  };
  const response = await api.put('/seller/profile', payload);
  return response.data;
}

export async function uploadSellerKycDocument({ documentType, documentReference = '', file }) {
  const formData = new FormData();
  formData.append('documentType', documentType);
  if (documentReference && documentReference.trim()) {
    formData.append('documentReference', documentReference.trim());
  }
  formData.append('file', file);

  const response = await api.post('/seller/kyc', formData);
  return response.data;
}

export async function fetchOwnedKycDocumentBlob(docId) {
  const response = await api.get(`/seller/kyc/${docId}/view`, {
    responseType: 'blob',
  });
  return response.data;
}

export async function deleteOwnedKycDocument(docId) {
  const response = await api.delete(`/seller/kyc/${docId}`);
  return response.data;
}
