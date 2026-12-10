import { useEffect } from 'react';

/**
 * Builds a reusable keydown handler that invokes onClose only when Escape is pressed and enabled.
 */
export function attachEscapeKeyListener({
  active,
  disabled = false,
  onEscape,
  targetWindow = typeof window !== 'undefined' ? window : null,
}) {
  if (!active || !targetWindow || typeof onEscape !== 'function') {
    return () => {};
  }

  const handleKeyDown = (event) => {
    if (event?.key === 'Escape' && !disabled) {
      onEscape();
    }
  };

  targetWindow.addEventListener('keydown', handleKeyDown);
  return () => targetWindow.removeEventListener('keydown', handleKeyDown);
}

/**
 * Dismisses a modal on Escape when open and not blocked by an active submission.
 */
export function useEscapeKey(active, onEscape, disabled = false) {
  useEffect(
    () => attachEscapeKeyListener({ active, disabled, onEscape }),
    [active, disabled, onEscape]
  );
}

export default useEscapeKey;
