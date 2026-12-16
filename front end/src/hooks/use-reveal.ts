import { useEffect } from "react";
export function useReveal() {
  useEffect(() => {
    const nodes = [...document.querySelectorAll<HTMLElement>("main > section:not(#home) > .container-narrow > *, [data-reveal]")];
    if (!('IntersectionObserver' in window) || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const observer = new IntersectionObserver(entries => entries.forEach(entry => {
      if(entry.isIntersecting){entry.target.classList.add('revealed');observer.unobserve(entry.target);}
    }),{threshold:.06});
    nodes.forEach(node => {node.classList.add('reveal');observer.observe(node);});
    return () => {observer.disconnect();nodes.forEach(node => node.classList.remove('reveal','revealed'));};
  }, []);
}
