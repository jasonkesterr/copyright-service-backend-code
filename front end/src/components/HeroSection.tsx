import { Button } from "@/components/ui/button";
import { AnchorLink } from "@/components/AnchorLink";
import heroBanner from "@/assets/hero-banner.jpg";

const HeroSection = () => {
  const stats = [
    { value: "8", label: "Types of creative work" },
    { value: "1", label: "Shared registration process" },
    { value: "5 or 10 years", label: "Registration options" },
    { value: "Your account", label: "Everything in one place" },
  ];

  return (
    <section id="home" className="relative min-h-screen flex items-center justify-center overflow-hidden">
      {/* Background Image */}
      <div className="absolute inset-0">
        <img
          src={heroBanner}
          alt="Copyright Protection"
          className="hero-image w-full h-full object-cover opacity-70"
        />
        <div className="absolute inset-0 bg-gradient-to-b from-background/60 via-background/40 to-background/80" />
      </div>

      {/* Content */}
      <div className="relative z-10 container-narrow py-32 md:py-40">
        <div className="max-w-4xl mx-auto text-center">
          {/* Tagline */}
          <p className="text-accent font-medium tracking-wide uppercase mb-4 animate-fade-in opacity-0" style={{ animationDelay: "0.1s" }}>
            Protecting Your Work Across the World & Into the Future
          </p>

          {/* Main Heading */}
          <h1 className="heading-xl mb-6 animate-fade-in opacity-0" style={{ animationDelay: "0.2s" }}>
            Your Creative Work.{" "}
            <span className="text-gradient-gold">Copyright Registration</span>
          </h1>

          {/* Subheading */}
          <p className="body-lg max-w-2xl mx-auto mb-10 animate-fade-in opacity-0" style={{ animationDelay: "0.3s" }}>
            Prepare your work, keep your records together, and explore the complete registration journey.
          </p>

          {/* CTA Buttons */}
          <div className="flex flex-col sm:flex-row gap-4 justify-center animate-fade-in opacity-0" style={{ animationDelay: "0.4s" }}>
            <Button variant="hero" size="xl" asChild><a href="/new">Register your work</a></Button>
            <Button variant="heroOutline" size="xl" asChild><AnchorLink href="#how-it-works">Explore the process</AnchorLink></Button>
          </div>
        </div>

        {/* Stats */}
        <div className="mt-20 grid grid-cols-2 md:grid-cols-4 gap-6 md:gap-8 animate-fade-in opacity-0" style={{ animationDelay: "0.5s" }}>
          {stats.map((stat, index) => (
            <div key={index} className="text-center p-6 rounded-xl bg-card/50 backdrop-blur-sm border border-border hover:border-accent/50 transition-all duration-300">
              <div className="text-3xl md:text-4xl font-bold text-gradient-gold mb-2">{stat.value}</div>
              <div className="text-muted-foreground text-sm">{stat.label}</div>
            </div>
          ))}
        </div>
      </div>

      {/* Scroll Indicator */}
      <div className="absolute bottom-8 left-1/2 transform -translate-x-1/2 animate-float">
        <div className="w-6 h-10 border-2 border-accent/50 rounded-full flex justify-center">
          <div className="w-1 h-3 bg-accent rounded-full mt-2 animate-glow" />
        </div>
      </div>
    </section>
  );
};

export default HeroSection;
