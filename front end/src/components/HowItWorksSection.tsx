import { UserPlus, CreditCard } from "lucide-react";
import MotionIcon from "./MotionIcon";
const steps = [
 {title:"Create your account",description:"Verify your email to open your local account.",icon:<UserPlus className="h-8 w-8"/>},
 {title:"Describe your work",description:"Add ownership, a title and your registration period.",icon:<MotionIcon name="file"/>},
 {title:"Prepare your files",description:"Select files or a folder. Review locally calculated checksums.",icon:<MotionIcon name="upload"/>},
 {title:"Review and checkout",description:"Check your basket, addresses and itemised totals.",icon:<CreditCard className="h-8 w-8"/>},
 {title:"Complete the demo",description:"Confirm a simulated payment and check your receipt.",icon:<MotionIcon name="check"/>}
];
export default function HowItWorksSection(){return <section id="how-it-works" className="section-padding bg-background"><div className="container-narrow">
 <div className="text-center max-w-3xl mx-auto mb-16"><h2 className="heading-lg mb-4">How It <span className="text-gradient-gold">Works</span></h2><p className="body-lg">One connected journey, from your first work to your next update.</p></div>
 <ol className="grid md:grid-cols-3 lg:grid-cols-5 gap-8">{steps.map(step=><li key={step.title} className="text-center group"><div className="w-20 h-20 mx-auto mb-6 rounded-full bg-card border border-accent/30 flex items-center justify-center text-accent group-hover:shadow-gold transition-shadow">{step.icon}</div><h3 className="font-display text-lg mb-3">{step.title}</h3><p className="text-sm text-muted-foreground">{step.description}</p></li>)}</ol>
 <p className="text-center mt-10 text-sm text-muted-foreground">Demo limits: 25 MiB per file · 100 MiB per selection · file contents stay on your device.</p>
 <div className="journey-links"><a href="/signup">Create an account</a><a href="/login">Sign in to the demo</a><a href="/registrations">Manage existing work</a></div>
 </div></section>}
