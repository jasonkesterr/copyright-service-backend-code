import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Mail, Phone, MapPin, Send } from "lucide-react";

const ContactSection = () => {
  const contactInfo = [
    {
      icon: Mail,
      label: "Email",
      value: "info@ukcopyrights.com",
      href: "mailto:info@ukcopyrights.com",
    },
    {
      icon: Phone,
      label: "Phone",
      value: "+44 (0) 20 1234 5678",
      href: "tel:+442012345678",
    },
    {
      icon: MapPin,
      label: "Address",
      value: "London, United Kingdom",
      href: "#",
    },
  ];

  return (
    <section id="contact" className="section-padding bg-background relative overflow-hidden">
      <div className="absolute top-0 right-0 w-1/2 h-1/2 bg-accent/5 rounded-full blur-3xl transform translate-x-1/2 -translate-y-1/2" />

      <div className="container-narrow relative z-10">
        <div className="text-center max-w-3xl mx-auto mb-16">
          <h2 className="heading-lg mb-4">
            Get in <span className="text-gradient-gold">Touch</span>
          </h2>
          <p className="body-lg">
            Have questions? Our team is here to help
          </p>
        </div>

        <div className="grid lg:grid-cols-2 gap-12">
          {/* Contact Form */}
          <div className="p-8 bg-card rounded-2xl border border-border">
            <h3 className="font-display text-xl font-semibold text-foreground mb-6">
              Send us a message
            </h3>
            <form className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="text-sm font-medium text-foreground mb-2 block">
                    Your Name
                  </label>
                  <Input
                    placeholder="John Doe"
                    className="bg-secondary border-border focus:border-accent"
                  />
                </div>
                <div>
                  <label className="text-sm font-medium text-foreground mb-2 block">
                    Your Email
                  </label>
                  <Input
                    type="email"
                    placeholder="john@example.com"
                    className="bg-secondary border-border focus:border-accent"
                  />
                </div>
              </div>
              <div>
                <label className="text-sm font-medium text-foreground mb-2 block">
                  Your Message
                </label>
                <Textarea
                  placeholder="How can we help you?"
                  rows={5}
                  className="bg-secondary border-border focus:border-accent resize-none"
                />
              </div>
              <Button variant="gold" className="w-full">
                <Send className="h-4 w-4 mr-2" />
                Send Message
              </Button>
            </form>
          </div>

          {/* Contact Info */}
          <div className="space-y-8">
            <div>
              <h3 className="font-display text-xl font-semibold text-foreground mb-6">
                Contact Information
              </h3>
              <div className="space-y-4">
                {contactInfo.map((item, index) => (
                  <a
                    key={index}
                    href={item.href}
                    className="flex items-center gap-4 p-4 bg-card rounded-xl border border-border hover:border-accent/50 transition-all duration-300 group"
                  >
                    <div className="w-12 h-12 rounded-xl bg-accent/10 flex items-center justify-center group-hover:bg-accent/20 transition-colors">
                      <item.icon className="h-5 w-5 text-accent" />
                    </div>
                    <div>
                      <p className="text-sm text-muted-foreground">{item.label}</p>
                      <p className="font-medium text-foreground">{item.value}</p>
                    </div>
                  </a>
                ))}
              </div>
            </div>

            {/* Service Strengths */}
            <div className="p-6 bg-card rounded-2xl border border-border">
              <h4 className="font-display text-lg font-semibold text-accent mb-4">
                Additional Service Strengths
              </h4>
              <ul className="space-y-2 text-sm text-muted-foreground">
                <li className="flex items-center gap-2">
                  <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                  Over 20 years of legal experience
                </li>
                <li className="flex items-center gap-2">
                  <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                  Specialist IP law background
                </li>
                <li className="flex items-center gap-2">
                  <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                  Confidential & secure process
                </li>
                <li className="flex items-center gap-2">
                  <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                  Ideal for individuals, creators, businesses & law firms
                </li>
              </ul>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};

export default ContactSection;
