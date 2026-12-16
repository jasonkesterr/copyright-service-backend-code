import { Star, Quote } from "lucide-react";

const TestimonialsSection = () => {
  const testimonials = [
    {
      quote: "It's exactly what I've been looking for. Rights & Marks is the most valuable business solution. Your support is exactly what our business has been lacking. I am so pleased with this product.",
      name: "Lucas Azevedo",
      role: "Developer",
    },
    {
      quote: "Your company is truly upstanding and stands behind its product 100%. We've used Trademark services for the last five years. It fits our needs perfectly. Happy to work with your Trademark Services. It's incredible.",
      name: "Georgia Holden",
      role: "Senior Marketer",
    },
    {
      quote: "Thanks to Rights & Marks Copyright Services — what a great service. Keep up the excellent work. Copyright protection is the most valuable business resource we have ever purchased. Thank you!",
      name: "Hayden Welch",
      role: "Designer",
    },
  ];

  return (
    <section className="section-padding bg-background relative overflow-hidden">
      <div className="container-narrow relative z-10">
        <div className="text-center max-w-3xl mx-auto mb-16">
          <h2 className="heading-lg mb-4">
            What Our <span className="text-gradient-gold">Clients Say</span>
          </h2>
          <p className="body-lg">
            Join over 100,000 satisfied creators who trust us with their work
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
          {testimonials.map((testimonial, index) => (
            <div
              key={index}
              className="relative p-8 bg-card rounded-2xl border border-border hover:border-accent/50 transition-all duration-300 group card-hover"
            >
              {/* Quote Icon */}
              <div className="absolute -top-4 left-8">
                <div className="w-8 h-8 rounded-full bg-gradient-gold flex items-center justify-center shadow-gold">
                  <Quote className="h-4 w-4 text-accent-foreground" />
                </div>
              </div>

              {/* Stars */}
              <div className="flex gap-1 mb-4 pt-2">
                {[...Array(5)].map((_, i) => (
                  <Star key={i} className="h-4 w-4 fill-accent text-accent" />
                ))}
              </div>

              {/* Quote */}
              <p className="text-foreground mb-6 leading-relaxed italic">
                "{testimonial.quote}"
              </p>

              {/* Author */}
              <div className="flex items-center gap-3">
                <div className="w-12 h-12 rounded-full bg-accent/10 flex items-center justify-center">
                  <span className="text-accent font-semibold text-lg">
                    {testimonial.name.charAt(0)}
                  </span>
                </div>
                <div>
                  <p className="font-semibold text-foreground">{testimonial.name}</p>
                  <p className="text-sm text-muted-foreground">{testimonial.role}</p>
                </div>
              </div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
};

export default TestimonialsSection;
