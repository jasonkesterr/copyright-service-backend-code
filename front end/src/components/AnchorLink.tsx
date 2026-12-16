import { useLocation, useNavigate } from "react-router-dom";
import React from "react";

interface AnchorLinkProps extends React.AnchorHTMLAttributes<HTMLAnchorElement> {
  href: string;
  children: React.ReactNode;
}

export const AnchorLink = ({ href, children, className, onClick, ...props }: AnchorLinkProps) => {
  const location = useLocation();
  const navigate = useNavigate();

  const handleClick = (e: React.MouseEvent<HTMLAnchorElement>) => {
    onClick?.(e);
    if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();

    // Extract the hash/anchor from the href (remove # if present)
    const hash = href.startsWith("#") ? href.slice(1) : href.split("#")[1];
    
    if (!hash) return;

    // If not on home page, navigate there first with the hash
    if (location.pathname !== "/") {
      navigate(`/#${hash}`);
      // Scroll after a delay to ensure the page has rendered
      setTimeout(() => {
        const element = document.getElementById(hash);
        if (element) {
          element.scrollIntoView({ behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
        }
      }, 100);
      return;
    }

    // If already on home page, just scroll to the element
    const element = document.getElementById(hash);
    if (element) {
      element.scrollIntoView({ behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
    }
  };

  return (
    <a href={href} onClick={handleClick} className={className} {...props}>
      {children}
    </a>
  );
};
