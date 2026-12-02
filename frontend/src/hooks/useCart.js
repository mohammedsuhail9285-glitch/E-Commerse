import { useContext } from 'react';
import { CartContext } from '../context/cartContextInstance';

/**
 * Custom hook to access shopping cart state and actions from {@link CartProvider}.
 */
export function useCart() {
  const context = useContext(CartContext);
  if (!context) {
    throw new Error('useCart must be used within a CartProvider.');
  }
  return context;
}

export default useCart;
