import { useNavigate } from 'react-router-dom';
import { ShoppingCart } from 'lucide-react';
import EmptyState from '../common/EmptyState';

export function CartEmptyState() {
  const navigate = useNavigate();

  return (
    <EmptyState
      icon={ShoppingCart}
      title="Your cart is empty"
      description="Looks like you haven't added any products yet. Browse our catalogue to find something you need."
      actionLabel="Continue Shopping"
      onAction={() => navigate('/products')}
    />
  );
}

export default CartEmptyState;
