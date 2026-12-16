import Header from "@/components/Header";
import Footer from "@/components/Footer";
import { Scale, Shield, Lightbulb, DollarSign, Globe } from "lucide-react";

const CopyrightLaw = () => {
  const whyMatters = [
    {
      icon: Shield,
      title: "Protects Creators' Rights",
      description: "Grants exclusive control over original works and rewards originality",
    },
    {
      icon: Scale,
      title: "Prevents Unauthorized Use",
      description: "Stops unauthorized copying, distribution, or misuse of your work",
    },
    {
      icon: DollarSign,
      title: "Enables Revenue Generation",
      description: "Helps creators earn income through licensing and royalties",
    },
    {
      icon: Lightbulb,
      title: "Encourages Innovation",
      description: "Promotes creativity, cultural growth, and new artistic expression",
    },
  ];

  return (
    <div className="min-h-screen bg-background">
      <Header />
      <main className="pt-32 pb-16">
        <div className="container-narrow">
          <div className="max-w-4xl mx-auto">
            <h1 className="heading-lg mb-8">
              What is <span className="text-gradient-gold">Copyright Law?</span>
            </h1>
            
            <div className="prose prose-invert max-w-none space-y-12">
              {/* Definition */}
              <section className="p-8 bg-card rounded-2xl border border-border">
                <p className="text-lg text-muted-foreground leading-relaxed">
                  Copyright law is a form of intellectual property protection that grants creators exclusive rights over original works such as books, music, films, artwork, software, and other creative content. It allows the creator to control the use, reproduction, distribution, and licensing of their work for a limited period.
                </p>
              </section>

              {/* Why Copyright Matters */}
              <section>
                <h2 className="heading-md mb-8 text-center">
                  Why Copyright <span className="text-gradient-gold">Matters</span>
                </h2>
                <div className="grid md:grid-cols-2 gap-6">
                  {whyMatters.map((item, index) => (
                    <div
                      key={index}
                      className="p-6 bg-card rounded-xl border border-border hover:border-accent/50 transition-all duration-300 group"
                    >
                      <div className="w-12 h-12 rounded-lg bg-accent/10 flex items-center justify-center mb-4 group-hover:bg-accent/20 transition-colors">
                        <item.icon className="h-6 w-6 text-accent" />
                      </div>
                      <h3 className="font-display text-lg font-semibold text-foreground mb-2">
                        {item.title}
                      </h3>
                      <p className="text-muted-foreground text-sm">
                        {item.description}
                      </p>
                    </div>
                  ))}
                </div>
              </section>

              {/* Key Rights */}
              <section className="p-8 bg-secondary/30 rounded-2xl">
                <h2 className="font-display text-xl font-semibold text-foreground mb-6">
                  Rights Granted by Copyright
                </h2>
                <div className="grid md:grid-cols-2 gap-4">
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to reproduce the work</p>
                  </div>
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to distribute copies</p>
                  </div>
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to create derivative works</p>
                  </div>
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to publicly display or perform</p>
                  </div>
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to license to others</p>
                  </div>
                  <div className="flex items-start gap-3">
                    <span className="w-2 h-2 rounded-full bg-accent mt-2 flex-shrink-0" />
                    <p className="text-muted-foreground">Right to transfer ownership</p>
                  </div>
                </div>
              </section>

              {/* CTA */}
              <section className="text-center">
                <p className="text-muted-foreground mb-6">
                  Protect your creative work with court-admissible evidence of ownership.
                </p>
                <a
                  href="/#pricing"
                  className="inline-flex items-center justify-center bg-gradient-gold text-accent-foreground font-semibold px-8 py-4 rounded-lg hover:shadow-gold-lg transition-all duration-300"
                >
                  Register Your Work Today
                </a>
              </section>
            </div>
          </div>
        </div>
      </main>
      <Footer />
    </div>
  );
};

export default CopyrightLaw;
