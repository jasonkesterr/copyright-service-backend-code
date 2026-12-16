import { useState, useEffect, useRef } from "react";
import { Button } from "@/components/ui/button";
import { Menu, X, Phone } from "lucide-react";
import { AnchorLink } from "@/components/AnchorLink";
import logo from "@/assets/logo.png";

const Header = () => {
  const [isScrolled, setIsScrolled] = useState(false);
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);

  const menuButton = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    const close = (event: KeyboardEvent) => { if(event.key === "Escape" && isMobileMenuOpen) {setIsMobileMenuOpen(false);menuButton.current?.focus();} };
    window.addEventListener("keydown", close);
    return () => window.removeEventListener("keydown", close);
  }, [isMobileMenuOpen]);

  useEffect(() => {
    const handleScroll = () => {
      setIsScrolled(window.scrollY > 20);
    };
    handleScroll();
    window.addEventListener("scroll", handleScroll, { passive: true });
    return () => window.removeEventListener("scroll", handleScroll);
  }, []);

  const navLinks = [
    { label: "Home", href: "#home" },
    { label: "About Us", href: "#about" },
    { label: "Services", href: "#services" },
    { label: "Pricing", href: "#pricing" },
    { label: "How It Works", href: "#how-it-works" },
  ];

  return (
    <header
      className={`fixed top-0 left-0 right-0 z-50 transition-all duration-300 ${
        isScrolled || isMobileMenuOpen
          ? "bg-background/95 backdrop-blur-md shadow-lg border-b border-border"
          : "bg-transparent"
      }`}
    >
      <div className="container-narrow">
        <div className="flex items-center justify-between h-28">
          {/* Logo */}
          <AnchorLink href="#home" className="flex items-center gap-3">
            <img src={logo} alt="UK Copyrights" className="h-24 w-auto" />
          </AnchorLink>

          {/* Desktop Navigation */}
          <nav className="hidden lg:flex items-center gap-1">
            {navLinks.map((link) => (
              <AnchorLink
                key={link.label}
                href={link.href}
                className="px-2 py-2 text-foreground/80 hover:text-accent transition-colors font-medium"
              >
                {link.label}
              </AnchorLink>
            ))}
          </nav>

          {/* Desktop CTA */}
          <div className="hidden lg:flex items-center gap-4">
            <Button variant="goldOutline" size="sm" asChild><a href="/login">Sign In</a></Button>
            <Button variant="gold" size="sm" asChild><a href="/new">Register</a></Button>
          </div>

          {/* Mobile Menu Button */}
          <button
            ref={menuButton}
            aria-label={isMobileMenuOpen ? "Close navigation" : "Open navigation"}
            aria-expanded={isMobileMenuOpen}
            aria-controls="mobile-navigation"
            className="lg:hidden p-2 text-foreground"
            onClick={() => setIsMobileMenuOpen(!isMobileMenuOpen)}
          >
            {isMobileMenuOpen ? <X className="h-6 w-6" /> : <Menu className="h-6 w-6" />}
          </button>
        </div>

        {/* Mobile Menu */}
        {isMobileMenuOpen && (
          <div id="mobile-navigation" className="lg:hidden py-4 border-t border-border animate-fade-in">
            <nav className="flex flex-col gap-2">
              {navLinks.map((link) => (
                <AnchorLink
                  key={link.label}
                  href={link.href}
                  className="px-4 py-3 text-foreground/80 hover:text-accent hover:bg-secondary/50 rounded-md transition-colors font-medium"
                  onClick={() => setIsMobileMenuOpen(false)}
                >
                  {link.label}
                </AnchorLink>
              ))}
              <div className="flex gap-2 mt-4 px-4">
                <Button variant="goldOutline" size="sm" className="flex-1" asChild><a href="/login">Sign In</a></Button>
                <Button variant="gold" size="sm" className="flex-1" asChild><a href="/new">Register</a></Button>
              </div>
            </nav>
          </div>
        )}
      </div>
    </header>
  );
};

export default Header;
