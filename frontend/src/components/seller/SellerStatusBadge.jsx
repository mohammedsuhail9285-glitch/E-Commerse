import {
  formatKycStatusLabel,
  formatSellerApprovalLabel,
  getKycStatusBadgeClass,
  getSellerApprovalBadgeClass,
} from '../../services/sellerService.js';
import {
  formatProductApprovalLabel,
  getProductApprovalBadgeClass,
} from '../../services/sellerProductService.js';

export function SellerStatusBadge({ status }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${getSellerApprovalBadgeClass(
        status
      )}`}
    >
      {formatSellerApprovalLabel(status)}
    </span>
  );
}

export function KycStatusBadge({ status }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${getKycStatusBadgeClass(
        status
      )}`}
    >
      {formatKycStatusLabel(status)}
    </span>
  );
}

export function ProductApprovalBadge({ status }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${getProductApprovalBadgeClass(
        status
      )}`}
    >
      {formatProductApprovalLabel(status)}
    </span>
  );
}
