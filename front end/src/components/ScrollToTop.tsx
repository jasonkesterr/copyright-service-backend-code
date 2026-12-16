import { useEffect } from "react";
import { useLocation } from "react-router-dom";

export const ScrollToTop = () => {
  const { pathname, hash } = useLocation();

  useEffect(() => {
    // If there's a hash, don't scroll to top - let anchor links handle it
    if (hash) return;
    
    // Otherwise scroll to top when pathname changes
    window.scrollTo(0, 0);
  }, [pathname, hash]);

  return null;
};
