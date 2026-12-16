import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion";

const FAQSection = () => {
  const faqs = [
    {
      question: "What types of work can I protect?",
      answer: "You can protect any original creative work including written works, music, software, photography, artwork, films, academic papers, and business documents. Essentially, any work that qualifies for copyright protection under UK and international law can be registered with our service.",
    },
    {
      question: "Is my file stored permanently?",
      answer: "Yes, depending on your chosen plan. Our Standard plan provides 5 years of secure storage, while our Long-Term Secure Storage plan offers lifetime storage. All files are encrypted and stored in secure, redundant data centers.",
    },
    {
      question: "Is this legally recognised?",
      answer: "Yes, our certificates are accepted as evidence in UK courts and are recognized internationally through the Berne Convention, which covers 180+ countries. Our service provides independent, third-party proof of creation date and ownership.",
    },
    {
      question: "Can I update or modify a certificate?",
      answer: "Once a certificate is issued, it cannot be modified to maintain its integrity as legal evidence. However, you can register updated versions of your work as new deposits. Our Deposit + Digital Support plan offers reduced rates for updates.",
    },
    {
      question: "Do you own rights to my work?",
      answer: "Absolutely not. We never claim any rights to your work. Our role is solely to provide evidence of your ownership. You retain full copyright and all associated rights to your creative work at all times.",
    },
  ];

  return (
    <section id="faqs" className="section-padding bg-secondary/20 relative overflow-hidden">
      <div className="container-narrow relative z-10">
        <div className="text-center max-w-3xl mx-auto mb-16">
          <h2 className="heading-lg mb-4">
            Frequently Asked <span className="text-gradient-gold">Questions</span>
          </h2>
          <p className="body-lg">
            Find answers to common questions about our copyright protection service
          </p>
        </div>

        <div className="max-w-3xl mx-auto">
          <Accordion type="single" collapsible className="space-y-4">
            {faqs.map((faq, index) => (
              <AccordionItem
                key={index}
                value={`item-${index}`}
                className="bg-card rounded-xl border border-border px-6 data-[state=open]:border-accent/50 transition-all duration-300"
              >
                <AccordionTrigger className="text-left font-display text-lg font-semibold text-foreground hover:text-accent hover:no-underline py-6">
                  {faq.question}
                </AccordionTrigger>
                <AccordionContent className="text-muted-foreground pb-6 leading-relaxed">
                  {faq.answer}
                </AccordionContent>
              </AccordionItem>
            ))}
          </Accordion>
        </div>
      </div>
    </section>
  );
};

export default FAQSection;
