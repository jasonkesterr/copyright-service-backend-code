import { Button } from "@/components/ui/button";
import { Check } from "lucide-react";
const plans = [{years:5,price:"£60.00",description:"A clear starting point for your original work."},{years:10,price:"£108.00",description:"A longer term for your deposit."},{years:"lifetime",price:"£300.00",description:"Awaiting policy approval. Unavailable in checkout."}];
export default function PricingSection() {
 return <section id="pricing" className="section-padding bg-secondary/20"><div className="container-narrow">
  <div className="text-center max-w-3xl mx-auto mb-16"><h2 className="heading-lg mb-4">Simple, Transparent <span className="text-gradient-gold">Pricing</span></h2><p className="body-lg">Choose your registration period. Review every detail before continuing.</p></div>
  <div className="grid md:grid-cols-3 gap-6 max-w-6xl mx-auto">{plans.map(plan => <article key={plan.years} className={`p-8 rounded-2xl bg-card border ${plan.years==='lifetime'?'border-accent shadow-gold':'border-border'} card-hover`}>
   <p className="text-accent text-sm mb-3">{plan.years==='lifetime'?'Lifetime':'Standard term'}</p><h3 className="font-display text-2xl mb-3">{plan.years==='lifetime'?'Lifetime':`${plan.years}-year`} registration</h3><p className="text-muted-foreground mb-6">{plan.description}</p><p className="text-5xl text-accent mb-2">{plan.price}</p><p className="text-sm text-muted-foreground mb-7">GBP · VAT included · demo price</p>
   <ul className="space-y-4 mb-8">{['One shared work-registration form','Local file preparation and checksum','Demo certificate and account records','Optional paper certificates and labels'].map(text=><li key={text} className="flex items-center gap-3 text-muted-foreground"><Check className="h-4 w-4 shrink-0 text-accent"/>{text}</li>)}</ul>
   {plan.years==="lifetime"?<Button disabled className="w-full">Unavailable</Button>:<Button variant={plan.years==='lifetime'?'gold':'goldOutline'} className="w-full" asChild><a href={`/new?term=${plan.years}`}>Start {plan.years==='lifetime'?'Lifetime':`${plan.years}-year`} registration</a></Button>}
  </article>)}</div><p className="text-center text-sm text-muted-foreground mt-8">Illustrative demo prices. Printed extras and delivery are itemised at checkout. No payment is taken.</p>
 </div></section>;
}
