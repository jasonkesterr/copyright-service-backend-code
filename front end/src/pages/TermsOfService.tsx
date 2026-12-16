import Header from "@/components/Header";
import Footer from "@/components/Footer";

const TermsOfService = () => {
  return (
    <div className="min-h-screen bg-background">
      <Header />
      <main className="pt-32 pb-16">
        <div className="container-narrow">
          <div className="max-w-4xl mx-auto">
            <h1 className="heading-lg mb-8">
              Terms of <span className="text-gradient-gold">Service</span>
            </h1>
            
            <div className="prose prose-invert max-w-none space-y-8">
              <p className="text-muted-foreground">
                Welcome to [Your Company Name]. By accessing or using our website, services, or products, you agree to comply with the following Terms of Service.
              </p>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">1. Acceptance of Terms</h2>
                <p className="text-muted-foreground">
                  By using our website, you agree to these terms, applicable laws, and regulations. If you disagree, discontinue use immediately.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">2. Use of Services</h2>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    You may only use our services for lawful purposes.
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    You must not harm, disrupt, or interfere with the website or services.
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Unauthorized access, reproduction, distribution, or misuse of content is prohibited.
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">3. Account Registration</h2>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Some services require creating an account.
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    You are responsible for safeguarding your login details.
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    You must provide accurate and complete registration information.
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">4. Intellectual Property</h2>
                <p className="text-muted-foreground mb-2">
                  All content (text, graphics, logos, images, software) is owned by [Your Company Name] or its licensors.
                </p>
                <p className="text-muted-foreground">
                  Reproduction, distribution, or derivative creation requires written permission.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">5. User-Generated Content</h2>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    By submitting content, you grant us a non-exclusive, royalty-free, worldwide license to use and distribute it.
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    You confirm that you own or have rights to the content you submit.
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">6. Limitation of Liability</h2>
                <p className="text-muted-foreground">
                  [Your Company Name] is not liable for any direct or indirect damages arising from your use of the website or inability to access services.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">7. Termination</h2>
                <p className="text-muted-foreground">
                  We may suspend or terminate your access at any time for violations or necessary reasons.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">8. Privacy</h2>
                <p className="text-muted-foreground">
                  Your use of the site is also governed by our <a href="/privacy" className="text-accent hover:underline">Privacy Policy</a>.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">9. Governing Law</h2>
                <ul className="space-y-2 text-muted-foreground">
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    These terms are governed by the laws of [Your Country/State].
                  </li>
                  <li className="flex items-start gap-2">
                    <span className="text-accent mt-1">•</span>
                    Disputes will fall under the jurisdiction of courts located in [Location].
                  </li>
                </ul>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">10. Changes to Terms</h2>
                <p className="text-muted-foreground">
                  We may update terms periodically. Continued use after updates indicates acceptance.
                </p>
              </section>

              <section className="p-6 bg-card rounded-xl border border-border">
                <h2 className="font-display text-xl font-semibold text-foreground mb-4">Contact Us</h2>
                <p className="text-muted-foreground">
                  Email: [your email]<br />
                  Phone: [your phone number]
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

export default TermsOfService;
