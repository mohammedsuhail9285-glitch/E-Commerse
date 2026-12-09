import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  deleteOwnedKycDocument,
  fetchMySellerProfile,
  fetchOwnedKycDocumentBlob,
  registerSellerAccount,
  updateMySellerProfile,
  uploadSellerKycDocument,
  validateKycFile,
  validateSellerProfileForm,
  validateSellerRegisterForm,
} from './sellerService.js';
import {
  activateAdminSeller,
  approveAdminSeller,
  deactivateAdminSeller,
  fetchAdminSellerDetails,
  fetchAdminSellerKycBlob,
  fetchAdminSellers,
  rejectAdminSeller,
  suspendAdminSeller,
  updateAdminSellerCommission,
  validateCommissionRateInput,
  verifyAdminSellerKyc,
} from './adminService.js';

const BASE_REGISTER_VALUES = {
  ownerName: 'Meera Sundaram',
  email: 'meera@pollachitraders.in',
  phone: '+91 9842211000',
  password: 'StrongSeller!2026',
  confirmPassword: 'StrongSeller!2026',
  shopName: 'Kovai Naturals',
  businessName: 'Kovai Naturals Proprietorship',
  businessType: 'PROPRIETORSHIP',
  description: 'Cold-pressed coconut and sesame oils from Pollachi',
  supportEmail: '',
  supportPhone: '',
  addressLine1: '45 Raja Mill Road',
  addressLine2: '',
  city: 'Pollachi',
  state: 'Tamil Nadu',
  postalCode: '642001',
  serviceCities: 'Pollachi, Coimbatore',
  panNumber: 'ABCDE1234F',
  gstin: '',
};

test('validateSellerRegisterForm and validateSellerProfileForm enforce conditional GST and PAN validation', () => {
  assert.deepEqual(validateSellerRegisterForm(BASE_REGISTER_VALUES), {});

  const invalid = validateSellerRegisterForm({
    ...BASE_REGISTER_VALUES,
    email: 'invalid-email',
    confirmPassword: 'DifferentPassword!1',
    panNumber: 'BADPAN',
    gstin: 'BADGSTIN',
    serviceCities: ' ,  ',
  });
  assert.ok(invalid.email);
  assert.ok(invalid.confirmPassword);
  assert.ok(invalid.panNumber);
  assert.ok(invalid.gstin);
  assert.ok(invalid.serviceCities);

  assert.deepEqual(
    validateSellerRegisterForm({
      ...BASE_REGISTER_VALUES,
      gstin: '33ABCDE1234F1Z5',
    }),
    {}
  );

  // Profile form requires explicit support contacts and permits blank PAN to preserve existing
  assert.deepEqual(
    validateSellerProfileForm({
      ...BASE_REGISTER_VALUES,
      supportEmail: 'support@pollachitraders.in',
      supportPhone: '+91 9842211000',
      panNumber: '',
    }),
    {}
  );
  const badProfile = validateSellerProfileForm({
    ...BASE_REGISTER_VALUES,
    supportEmail: '',
    supportPhone: '',
    panNumber: '123',
  });
  assert.ok(badProfile.supportEmail);
  assert.ok(badProfile.supportPhone);
  assert.ok(badProfile.panNumber);
});

test('validateKycFile allows JPEG/PNG/WebP/PDF within 5 MB and rejects empty/oversized/unsupported files', () => {
  assert.equal(validateKycFile({ type: 'application/pdf', size: 1024 * 120 }), '');
  assert.equal(validateKycFile({ type: 'image/webp; charset=utf-8', size: 2048 }), '');
  assert.match(validateKycFile(null), /select a document/);
  assert.match(validateKycFile({ type: 'image/svg+xml', size: 1024 }), /Only JPEG, PNG, WebP, or PDF/);
  assert.match(validateKycFile({ type: 'image/jpeg', size: 0 }), /must not be empty/);
  assert.match(validateKycFile({ type: 'application/pdf', size: 5 * 1024 * 1024 + 1 }), /must not exceed 5 MB/);
});

test('sellerService dispatches authenticated registration, profile, and private KYC endpoints', async () => {
  const originalGet = api.get;
  const originalPost = api.post;
  const originalPut = api.put;
  const originalDelete = api.delete;
  const calls = [];

  try {
    api.post = async (url, body) => {
      calls.push({ method: 'POST', url, body });
      return { data: { id: 9, url } };
    };
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, config });
      return { data: { shopName: 'Kovai Naturals' } };
    };
    api.put = async (url, body) => {
      calls.push({ method: 'PUT', url, body });
      return { data: { shopName: body.shopName } };
    };
    api.delete = async (url) => {
      calls.push({ method: 'DELETE', url });
      return { data: { deleted: true } };
    };

    await registerSellerAccount(BASE_REGISTER_VALUES);
    assert.equal(calls[0].method, 'POST');
    assert.equal(calls[0].url, '/seller/register');
    assert.equal(calls[0].body.gstin, null);
    assert.equal(calls[0].body.supportEmail, 'meera@pollachitraders.in');

    await fetchMySellerProfile();
    assert.equal(calls[1].url, '/seller/me');

    await updateMySellerProfile({
      ...BASE_REGISTER_VALUES,
      supportEmail: 'care@pollachitraders.in',
      supportPhone: '+91 9842211000',
      panNumber: '',
    });
    assert.equal(calls[2].method, 'PUT');
    assert.equal(calls[2].url, '/seller/profile');
    assert.equal(calls[2].body.panNumber, null);

    await uploadSellerKycDocument({
      documentType: 'PAN_CARD',
      documentReference: 'ABCDE1234F',
      file: { name: 'pan.pdf' },
    });
    assert.equal(calls[3].method, 'POST');
    assert.equal(calls[3].url, '/seller/kyc');
    assert.ok(calls[3].body instanceof FormData);

    await fetchOwnedKycDocumentBlob(9);
    assert.deepEqual(calls[4], {
      method: 'GET',
      url: '/seller/kyc/9/view',
      config: { responseType: 'blob' },
    });

    await deleteOwnedKycDocument(9);
    assert.deepEqual(calls[5], { method: 'DELETE', url: '/seller/kyc/9' });
  } finally {
    api.get = originalGet;
    api.post = originalPost;
    api.put = originalPut;
    api.delete = originalDelete;
  }
});

test('adminService manages paginated sellers, KYC verification, lifecycle moderation, and commission', async () => {
  const originalGet = api.get;
  const originalPatch = api.patch;
  const calls = [];

  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, config });
      return { data: { ok: true } };
    };
    api.patch = async (url, body) => {
      calls.push({ method: 'PATCH', url, body });
      return { data: { ok: true } };
    };

    await fetchAdminSellers({ search: '  pollachi ', status: 'PENDING_APPROVAL', active: 'INACTIVE', page: 1, size: 10 });
    await fetchAdminSellerDetails(15);
    await approveAdminSeller(15, '4.50');
    await rejectAdminSeller(15, '  Blurry PAN scan  ');
    await suspendAdminSeller(15, '  Delayed fulfillment  ');
    await activateAdminSeller(15);
    await deactivateAdminSeller(15);
    await updateAdminSellerCommission(15, '6.25');
    await verifyAdminSellerKyc(15, 9, { status: 'VERIFIED', reviewNotes: ' Matched ' });
    await fetchAdminSellerKycBlob(15, 9);

    assert.equal(calls[0].url, '/admin/sellers');
    assert.deepEqual(calls[0].config.params, {
      sortDir: 'desc',
      page: 1,
      size: 10,
      search: 'pollachi',
      status: 'PENDING_APPROVAL',
      active: false,
    });
    assert.equal(calls[1].url, '/admin/sellers/15');
    assert.deepEqual(calls[2], { method: 'PATCH', url: '/admin/sellers/15/approve', body: { commissionRate: 4.5 } });
    assert.deepEqual(calls[3], { method: 'PATCH', url: '/admin/sellers/15/reject', body: { reason: 'Blurry PAN scan' } });
    assert.deepEqual(calls[4], { method: 'PATCH', url: '/admin/sellers/15/suspend', body: { reason: 'Delayed fulfillment' } });
    assert.equal(calls[5].url, '/admin/sellers/15/activate');
    assert.equal(calls[6].url, '/admin/sellers/15/deactivate');
    assert.deepEqual(calls[7], { method: 'PATCH', url: '/admin/sellers/15/commission', body: { commissionRate: 6.25 } });
    assert.deepEqual(calls[8], {
      method: 'PATCH',
      url: '/admin/sellers/15/kyc/9',
      body: { status: 'VERIFIED', reviewNotes: 'Matched' },
    });
    assert.deepEqual(calls[9], {
      method: 'GET',
      url: '/admin/sellers/15/kyc/9/view',
      config: { responseType: 'blob' },
    });
  } finally {
    api.get = originalGet;
    api.patch = originalPatch;
  }
});

test('UTF-8 password byte limit and admin commission input validation work consistently with backend rules', () => {
  // 25 4-byte emoji characters = 25 chars (< 72) but 100 UTF-8 bytes (> 72)
  const over72BytePassword = '😀'.repeat(25);
  const pwErrors = validateSellerRegisterForm({
    ...BASE_REGISTER_VALUES,
    password: over72BytePassword,
    confirmPassword: over72BytePassword,
  });
  assert.equal(pwErrors.password, 'Password must not exceed 72 UTF-8 bytes.');

  assert.equal(validateCommissionRateInput('0.00'), '');
  assert.equal(validateCommissionRateInput('5'), '');
  assert.equal(validateCommissionRateInput('49.99'), '');
  assert.equal(validateCommissionRateInput('50.00'), '');
  assert.match(validateCommissionRateInput(''), /between 0\.00% and 50\.00%/);
  assert.match(validateCommissionRateInput('-1'), /non-negative number/);
  assert.match(validateCommissionRateInput('50.01'), /between 0\.00% and 50\.00%/);
  assert.match(validateCommissionRateInput('12.345'), /at most 2 decimal places/);
  assert.match(validateCommissionRateInput('abc'), /non-negative number/);
});
