import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from '../context/authContextInstance.js';
import { CartContext } from '../context/cartContextInstance.js';
import { Navbar } from '../components/navbar/Navbar.jsx';
import { Login } from './Login.jsx';
import { Account } from './Account.jsx';
import { SellerRegisterView } from './SellerRegister.jsx';
import { SellerDashboardView } from './SellerDashboard.jsx';
import { SellerProfileView } from './SellerProfile.jsx';
import { SellerKycView } from './SellerKyc.jsx';
import { AdminSellersView } from './AdminSellers.jsx';
import { AdminSellerDetailsView } from './AdminSellerDetails.jsx';

function renderWithRouter(element, initialPath = '/') {
  return renderToStaticMarkup(
    React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
  );
}

function renderWithContexts(element, authValue, initialPath = '/') {
  return renderToStaticMarkup(
    React.createElement(
      AuthContext.Provider,
      { value: authValue },
      React.createElement(
        CartContext.Provider,
        { value: { totalItems: 2 } },
        React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
      )
    )
  );
}

const SAMPLE_SELLER = {
  id: 15,
  shopName: 'Kovai Naturals',
  slug: 'kovai-naturals',
  ownerName: 'Meera Sundaram',
  businessName: 'Kovai Naturals Proprietorship',
  businessType: 'PROPRIETORSHIP',
  description: 'Cold-pressed oils sourced across Pollachi and Coimbatore.',
  accountEmail: 'meera@pollachitraders.in',
  supportEmail: 'care@pollachitraders.in',
  supportPhone: '+91 9842211000',
  addressLine1: '45 Raja Mill Road',
  addressLine2: '',
  city: 'Pollachi',
  state: 'Tamil Nadu',
  postalCode: '642001',
  serviceCities: 'Pollachi, Coimbatore',
  panMasked: 'AB*****34F',
  gstin: null,
  approvalStatus: 'PENDING_APPROVAL',
  houseSeller: false,
  active: false,
  operational: false,
  userActive: true,
  commissionRate: 0,
  rejectionReason: null,
  suspensionReason: null,
  approvedAt: null,
  createdAt: '2026-12-09T09:00:00Z',
  gstRequired: false,
  missingRequiredDocuments: ['BANK_PROOF', 'BUSINESS_PROOF'],
  kycDocuments: [
    {
      id: 9,
      documentType: 'PAN_CARD',
      documentReference: 'XXXXXX234F',
      contentType: 'application/pdf',
      originalFilename: 'pan_card.pdf',
      byteSize: 245760,
      verificationStatus: 'VERIFIED',
      reviewNotes: 'PAN verified cleanly.',
    },
  ],
};

test('SellerRegisterView renders seller onboarding fields, conditional GST toggle, and background auth notice', () => {
  const html = renderWithRouter(
    React.createElement(SellerRegisterView, {
      authLoading: true,
      onFieldChange: () => () => {},
      onToggleGst: () => {},
      onTogglePassword: () => {},
      onSubmit: () => {},
    }),
    '/sell/register'
  );

  assert.match(html, /Sell on ShopSphere Marketplace/);
  assert.match(html, /Default platform commission starts at 0\.00%/);
  assert.match(html, /GST Registered/);
  assert.match(html, /GST certificate KYC upload is required only when a GSTIN is provided/);
  assert.match(html, /Register Seller Account/);
  assert.match(html, /Checking existing session in background\.\.\./);
});

test('SellerDashboardView renders pending, rejected, suspended, and operational banners cleanly', () => {
  const pendingHtml = renderWithRouter(
    React.createElement(SellerDashboardView, {
      seller: SAMPLE_SELLER,
      onRefresh: () => {},
    }),
    '/seller/dashboard'
  );
  assert.match(pendingHtml, /Kovai Naturals/);
  assert.match(pendingHtml, /Application Under Admin Review/);
  assert.match(pendingHtml, /BANK_PROOF, BUSINESS_PROOF/);
  assert.match(pendingHtml, /0\.00%/);
  assert.match(pendingHtml, /AB\*\*\*\*\*34F/);

  const rejectedHtml = renderWithRouter(
    React.createElement(SellerDashboardView, {
      seller: {
        ...SAMPLE_SELLER,
        approvalStatus: 'REJECTED',
        rejectionReason: 'Shop proof image was blurred',
      },
    }),
    '/seller/dashboard'
  );
  assert.match(rejectedHtml, /Seller Application Rejected/);
  assert.match(rejectedHtml, /Shop proof image was blurred/);

  const approvedHtml = renderWithRouter(
    React.createElement(SellerDashboardView, {
      seller: {
        ...SAMPLE_SELLER,
        approvalStatus: 'APPROVED',
        active: true,
        operational: true,
        missingRequiredDocuments: [],
      },
    }),
    '/seller/dashboard'
  );
  assert.match(approvedHtml, /Store Verified &amp; Active/);
});

test('SellerProfileView and SellerKycView display masked PAN, private KYC storage, and document actions', () => {
  const profileHtml = renderWithRouter(
    React.createElement(SellerProfileView, {
      seller: SAMPLE_SELLER,
      onFieldChange: () => () => {},
      onSubmit: () => {},
    }),
    '/seller/profile'
  );
  assert.match(profileHtml, /Shop &amp; Business Profile/);
  assert.match(profileHtml, /kovai-naturals/);
  assert.match(profileHtml, /Update PAN \(Current: AB\*\*\*\*\*34F\)/);
  assert.match(profileHtml, /Save Shop Profile/);

  const approvedProfileHtml = renderWithRouter(
    React.createElement(SellerProfileView, {
      seller: { ...SAMPLE_SELLER, approvalStatus: 'APPROVED', active: true, operational: true },
      onFieldChange: () => () => {},
      onSubmit: () => {},
    }),
    '/seller/profile'
  );
  assert.match(approvedProfileHtml, /require admin re-verification/);

  const kycHtml = renderWithRouter(
    React.createElement(SellerKycView, {
      seller: SAMPLE_SELLER,
      references: {},
      onReferenceChange: () => {},
      onUploadFile: () => {},
      onViewDocument: () => {},
      onRequestDelete: () => {},
    }),
    '/seller/kyc'
  );
  assert.match(kycHtml, /KYC Document Verification/);
  assert.match(kycHtml, /Private Authenticated Storage/);
  assert.match(kycHtml, /pan_card\.pdf/);
  assert.match(kycHtml, /XXXXXX234F/);
  assert.match(kycHtml, /PAN verified cleanly/);
  assert.match(kycHtml, /View Document/);
  assert.match(kycHtml, /Remove/);
  assert.match(kycHtml, /No document uploaded for Bank Account Verification Proof yet/);
});

test('AdminSellersView and AdminSellerDetailsView render marketplace moderation and house seller protection', () => {
  const listHtml = renderWithRouter(
    React.createElement(AdminSellersView, {
      sellersPage: {
        content: [
          {
            id: 1,
            shopName: 'ShopSphere Direct',
            slug: 'shopsphere-direct',
            ownerName: 'ShopSphere Operations',
            businessName: 'ShopSphere Direct',
            businessType: 'PRIVATE_LIMITED',
            accountEmail: null,
            city: 'Coimbatore',
            state: 'Tamil Nadu',
            approvalStatus: 'APPROVED',
            houseSeller: true,
            active: true,
            commissionRate: 0,
            verifiedKycCount: 0,
            totalKycCount: 0,
            createdAt: '2026-12-08T00:00:00Z',
          },
          {
            id: 15,
            shopName: 'Kovai Naturals',
            slug: 'kovai-naturals',
            ownerName: 'Meera Sundaram',
            businessName: 'Kovai Naturals Proprietorship',
            businessType: 'PROPRIETORSHIP',
            accountEmail: 'meera@pollachitraders.in',
            city: 'Pollachi',
            state: 'Tamil Nadu',
            approvalStatus: 'PENDING_APPROVAL',
            houseSeller: false,
            active: false,
            commissionRate: 0,
            verifiedKycCount: 1,
            totalKycCount: 2,
            createdAt: '2026-12-09T09:00:00Z',
          },
        ],
        page: 0,
        size: 10,
        totalElements: 2,
        totalPages: 1,
        first: true,
        last: true,
      },
      onSearchInputChange: () => {},
      onSearchSubmit: () => {},
      onStatusFilterChange: () => {},
      onActiveFilterChange: () => {},
      onSortDirChange: () => {},
    }),
    '/admin/sellers'
  );

  assert.match(listHtml, /Seller Management/);
  assert.match(listHtml, /ShopSphere Direct/);
  assert.match(listHtml, /House Store/);
  assert.match(listHtml, /Kovai Naturals/);
  assert.match(listHtml, /1\/2 verified/);

  const detailHtml = renderWithRouter(
    React.createElement(AdminSellerDetailsView, {
      seller: SAMPLE_SELLER,
      commissionInput: '0.00',
      reasonInput: '',
      kycNotes: {},
      onCommissionInputChange: () => {},
      onReasonInputChange: () => {},
      onKycNotesChange: () => {},
      onSaveCommission: () => {},
      onVerifyKyc: () => {},
      onViewKyc: () => {},
      onApprove: () => {},
      onRequestReject: () => {},
      onRequestSuspend: () => {},
    }),
    '/admin/sellers/15'
  );

  assert.match(detailHtml, /Business &amp; Compliance Profile/);
  assert.match(detailHtml, /Private KYC Documents/);
  assert.match(detailHtml, /Commission Foundation/);
  assert.match(detailHtml, /Approve Seller Store/);
  assert.match(detailHtml, /Reject Application/);
  assert.match(detailHtml, /Suspend &amp; Revoke Sessions/);

  const houseHtml = renderWithRouter(
    React.createElement(AdminSellerDetailsView, {
      seller: { ...SAMPLE_SELLER, id: 1, shopName: 'ShopSphere Direct', houseSeller: true, approvalStatus: 'APPROVED', active: true, kycDocuments: [] },
      onCommissionInputChange: () => {},
      onReasonInputChange: () => {},
      onKycNotesChange: () => {},
      onSaveCommission: () => {},
    }),
    '/admin/sellers/1'
  );
  assert.match(houseHtml, /Protected House Seller/);
  assert.match(houseHtml, /stays permanently approved and active/);
  assert.match(houseHtml, /Fixed Rate: 0\.00%/);
  assert.match(houseHtml, /Platform house store commission is locked at 0\.00%/);
  assert.doesNotMatch(houseHtml, /Update Rate/);
});

test('Navbar, Account, and Login support ROLE_SELLER routing without breaking customer navigation', () => {
  const guestAuth = {
    user: null,
    loading: false,
    isAuthenticated: false,
    isAdmin: false,
    isSeller: false,
    logout: async () => {},
  };
  const guestNavHtml = renderWithContexts(React.createElement(Navbar), guestAuth, '/products');
  assert.match(guestNavHtml, />Sell</);
  assert.match(guestNavHtml, />Sign In</);

  const sellerAuth = {
    user: {
      id: 41,
      fullName: 'Meera Sundaram',
      email: 'meera@pollachitraders.in',
      phone: '+91 9842211000',
      role: 'SELLER',
      createdAt: '2026-12-09T09:00:00Z',
    },
    loading: false,
    isAuthenticated: true,
    isAdmin: false,
    isSeller: true,
    logout: async () => {},
  };

  const sellerNavHtml = renderWithContexts(React.createElement(Navbar), sellerAuth, '/products');
  assert.match(sellerNavHtml, />Seller Portal</);

  const accountHtml = renderWithContexts(React.createElement(Account), sellerAuth, '/account');
  assert.match(accountHtml, /Seller Portal/);
  assert.match(accountHtml, /My Order History/);
  assert.match(accountHtml, /Open Guest Order Lookup/);
  assert.doesNotMatch(accountHtml, /do not have permission/);

  // Authenticated seller visiting /login triggers declarative Navigate redirect (renders empty on SSR)
  assert.equal(renderWithContexts(React.createElement(Login), sellerAuth, '/login'), '');
});
