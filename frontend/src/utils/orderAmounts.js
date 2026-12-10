export function getRemainingCodPayable(order) {
  if (order?.paymentMethod !== 'COD' || !Array.isArray(order.sellerOrders) || order.sellerOrders.length === 0) {
    return null;
  }

  const amountInCents = order.sellerOrders.reduce((total, shipment) => {
    if (shipment.status === 'CANCELLED' || shipment.codCollection) {
      return total;
    }
    return total + Math.round(Number(shipment.subtotalAmount || 0) * 100);
  }, 0);

  return amountInCents / 100;
}
