import Header from "@/components/Header";
import Footer from "@/components/Footer";

const CookiePolicy = () => {
  return (
    <div className="min-h-screen bg-background">
      <Header />
      <main className="pt-32 pb-16">
        <div className="container-narrow">
          <div className="max-w-4xl mx-auto">
            <h1 className="heading-lg mb-8">
              Cookie <span className="text-gradient-gold">Policy</span>
            </h1>
            
            <div className="prose prose-invert max-w-none space-y-8">
              <p className="text-muted-foreground">
                At [Your Company Name], we use cookies to enhance your browsing experience.
              </p>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">1. What Are Cookies?</h2>
                <p className="text-muted-foreground">
                  Cookies are small text files that store information about your visit. They help us understand how you interact with our website and enable certain functionalities.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">2. Types of Cookies We Use</h2>
                <div className="space-y-4">
                  <div className="p-4 bg-secondary/50 rounded-lg">
                    <h3 className="font-semibold text-accent mb-2">Necessary Cookies</h3>
                    <p className="text-muted-foreground text-sm">Essential for website functionality. These cookies enable basic functions like page navigation and access to secure areas.</p>
                  </div>
                  <div className="p-4 bg-secondary/50 rounded-lg">
                    <h3 className="font-semibold text-accent mb-2">Performance Cookies</h3>
                    <p className="text-muted-foreground text-sm">Help track site usage and errors. These cookies collect information about how visitors use our website.</p>
                  </div>
                  <div className="p-4 bg-secondary/50 rounded-lg">
                    <h3 className="font-semibold text-accent mb-2">Functional Cookies</h3>
                    <p className="text-muted-foreground text-sm">Remember preferences such as language and region settings to provide enhanced, personalized features.</p>
                  </div>
                  <div className="p-4 bg-secondary/50 rounded-lg">
                    <h3 className="font-semibold text-accent mb-2">Advertising/Targeting Cookies</h3>
                    <p className="text-muted-foreground text-sm">Deliver relevant ads based on your interests and browsing behavior across websites.</p>
                  </div>
                </div>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">3. Third-Party Cookies</h2>
                <p className="text-muted-foreground">
                  Third-party services (e.g., Google Analytics, social media platforms) may set their own cookies. These are governed by the respective third party's privacy policies.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">4. Your Cookie Choices</h2>
                <p className="text-muted-foreground mb-4">You may:</p>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Accept or decline cookies when prompted
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Delete existing cookies through your browser settings
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Block third-party cookies in your browser preferences
                  </li>
                </ul>
                <p className="text-muted-foreground mt-4 text-sm italic">
                  Note: Disabling certain cookies may affect website functionality and your user experience.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">5. Updates</h2>
                <p className="text-muted-foreground">
                  Changes to this policy will include a revised "Last Updated" date. We encourage you to review this policy periodically.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">6. Contact Us</h2>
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

export default CookiePolicy;
