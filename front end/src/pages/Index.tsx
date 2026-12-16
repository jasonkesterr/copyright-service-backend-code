import Header from "@/components/Header";
import HeroSection from "@/components/HeroSection";
import WhyProtectionSection from "@/components/WhyProtectionSection";
import ServicesSection from "@/components/ServicesSection";
import HowItWorksSection from "@/components/HowItWorksSection";
import PricingSection from "@/components/PricingSection";
import BerneSection from "@/components/BerneSection";

import AboutSection from "@/components/AboutSection";
import { useReveal } from "@/hooks/use-reveal";

import Footer from "@/components/Footer";

const Index = () => {
  useReveal();
  return (
    <div className="min-h-screen bg-background">
      <Header />
      <main id="main">
        {/* 1. Hero - First impression & value proposition */}
        <HeroSection />
        <p className="demo-note">Local test environment · Use fictional details and sample files only. Payments are simulated.</p>
        
        {/* 2. Services - Show what you protect (immediate value) */}
        <ServicesSection />
        
        {/* 3. Why Protection - Build understanding & urgency */}
        <WhyProtectionSection />
        
        {/* 4. How It Works - Simple process builds confidence */}
        <HowItWorksSection />
        
        {/* 5. Pricing - Convert interest to action */}
        <PricingSection />
        
        {/* 6. Testimonials - Social proof reinforces decision */}
        
        
        {/* 7. About - Build deeper trust */}
        <AboutSection />
        
        {/* 8. Berne Convention - Legal credibility */}
        <section id="berne">
          <BerneSection />
        </section>
        
        {/* 9. FAQs - Address remaining concerns */}
        
        
        {/* 10. Contact - Final conversion opportunity */}
        
      </main>
      <Footer />
    </div>
  );
};

export default Index;
