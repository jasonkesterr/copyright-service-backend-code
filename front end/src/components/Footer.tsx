import { Mail, Phone, MapPin } from "lucide-react";
import { Link } from "react-router-dom";
import { AnchorLink } from "@/components/AnchorLink";
import logo from "@/assets/logo.png";

const Footer = () => {
  const quickLinks = [
    { label: "Home", href: "#home" },
    { label: "About Us", href: "#about" },
    { label: "Services", href: "#services" },
    { label: "Pricing", href: "#pricing" },
  ];

  const copyrightInfo = [
    
    { label: "Berne Convention", href: "#berne" },
    { label: "What Copyright Protects", href: "#services" },
  ];

  const legalLinks = [
    { label: "Terms", href: "/terms", isRoute: false, external: true },
    { label: "Privacy", href: "/privacy", isRoute: false, external: true },
  ];

  return (
    <footer className="bg-secondary/30 border-t border-border">
      <div className="container-narrow section-padding">
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-12">
          {/* Brand Column */}
          <div className="lg:col-span-1">
            <img src={logo} alt="UK Copyrights" className="h-24 w-auto mb-6" />
            <p className="text-sm text-muted-foreground">Your creative work. One place to manage it.</p>
            <p className="text-sm text-muted-foreground mt-4">Interactive demo — no real registration or payment.</p>
          </div>

          {/* Quick Links */}
          <div>
            <h4 className="font-display font-semibold text-foreground mb-4">Quick Links</h4>
            <ul className="space-y-2">
              {quickLinks.map((link) => (
                <li key={link.label}>
                  <AnchorLink
                    href={link.href}
                    className="text-sm text-muted-foreground hover:text-accent transition-colors"
                  >
                    {link.label}
                  </AnchorLink>
                </li>
              ))}
            </ul>
          </div>

          {/* Copyright Info */}
          <div>
            <h4 className="font-display font-semibold text-foreground mb-4">Copyright Info</h4>
            <ul className="space-y-2">
              {copyrightInfo.map((link) => (
                <li key={link.label}>
                  <AnchorLink href={link.href} className="text-sm text-muted-foreground hover:text-accent transition-colors">{link.label}</AnchorLink>
                </li>
              ))}
            </ul>
          </div>

          {/* Legal */}
          <div>
            <h4 className="font-display font-semibold text-foreground mb-4">Legal</h4>
            <ul className="space-y-2">
              {legalLinks.map((link) => (
                <li key={link.label}>
                  {"external" in link && link.external ? (
                    <a href={link.href} className="text-sm text-muted-foreground hover:text-accent transition-colors">{link.label}</a>
                  ) : link.isRoute ? (
                    <Link
                      to={link.href}
                      className="text-sm text-muted-foreground hover:text-accent transition-colors"
                    >
                      {link.label}
                    </Link>
                  ) : (
                    <AnchorLink
                      href={link.href}
                      className="text-sm text-muted-foreground hover:text-accent transition-colors"
                    >
                      {link.label}
                    </AnchorLink>
                  )}
                </li>
              ))}
            </ul>
          </div>
        </div>

        {/* Bottom Bar */}
        <div className="mt-12 pt-8 border-t border-border">
          <div className="flex flex-col md:flex-row justify-between items-center gap-4">
            <p className="text-sm text-muted-foreground">
              © {new Date().getFullYear()} Copyright Vault (U.K.). Demo.
            </p>
            <p className="text-sm text-muted-foreground">
              Use fictional details only.
            </p>
          </div>
        </div>
      </div>
    </footer>
  );
};

export default Footer;
