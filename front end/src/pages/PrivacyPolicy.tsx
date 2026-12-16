import Header from "@/components/Header";
import Footer from "@/components/Footer";

const PrivacyPolicy = () => {
  return (
    <div className="min-h-screen bg-background">
      <Header />
      <main className="pt-32 pb-16">
        <div className="container-narrow">
          <div className="max-w-4xl mx-auto">
            <h1 className="heading-lg mb-8">
              Privacy <span className="text-gradient-gold">Policy</span>
            </h1>
            
            <div className="prose prose-invert max-w-none space-y-8">
              <p className="text-muted-foreground">
                At [Your Company Name], we are committed to protecting your personal information.
              </p>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">1. Information We Collect</h2>
                <div className="space-y-4 text-muted-foreground">
                  <div>
                    <h3 className="font-semibold text-foreground mb-2">Personal Information</h3>
                    <p>Name, email, phone number, billing details, and other information you provide.</p>
                  </div>
                  <div>
                    <h3 className="font-semibold text-foreground mb-2">Non-Personal Information</h3>
                    <p>IP address, browser type, device info, and usage data collected through cookies or analytics.</p>
                  </div>
                </div>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">2. How We Use Your Information</h2>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Provide and maintain services
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Process payments and send confirmations
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Communicate updates and offers
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Improve user experience
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Fulfil legal obligations
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">3. Sharing of Information</h2>
                <p className="text-muted-foreground mb-4">
                  We do not sell or trade your data. Information may be shared with:
                </p>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Service providers assisting our operations
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Legal authorities when required
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">4. Cookies and Tracking</h2>
                <p className="text-muted-foreground">
                  We use cookies to improve performance, user preference tracking, and content relevance. For more information, please see our <a href="/cookies" className="text-accent hover:underline">Cookie Policy</a>.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">5. Data Security</h2>
                <p className="text-muted-foreground">
                  We apply administrative, technical, and physical safeguards to protect your information.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">6. Your Rights</h2>
                <p className="text-muted-foreground mb-4">
                  Depending on your location, you may have rights to:
                </p>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Access, update, or delete your information
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Opt out of marketing
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Restrict or object to processing
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">7. Third-Party Links</h2>
                <p className="text-muted-foreground">
                  We are not responsible for privacy practices of external websites.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">8. Children's Privacy</h2>
                <p className="text-muted-foreground">
                  We do not knowingly collect data from children under 13.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">9. Changes to This Policy</h2>
                <p className="text-muted-foreground">
                  Updates will be posted with a "Last Updated" date.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">10. Contact Us</h2>
                <p className="text-muted-foreground">
                  Email: [your email]<br />
                  Phone: [your phone number]<br />
                  Address: [your office address]
                </p>
                <p className="text-sm text-muted-foreground mt-4">
                  Last Updated: [Date]
                </p>
              </section>
            </div>
          </div>
        </div>
      </main>
      <Footer />
    </div>
  );
};

export default PrivacyPolicy;
