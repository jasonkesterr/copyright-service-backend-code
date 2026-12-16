import { FileText, ShieldCheck, RefreshCw, FolderOpen } from "lucide-react";
const features = [
  {icon: FileText, title: "Describe your work", description: "Record a title, ownership details and a description."},
  {icon: FolderOpen, title: "Prepare your files", description: "Review file metadata and a locally calculated checksum."},
  {icon: RefreshCw, title: "Manage your records", description: "Explore updates, renewals and additional copies."},
  {icon: ShieldCheck, title: "Review every step", description: "Check your choices and totals before simulated payment."},
];
export default function WhyProtectionSection(){return <section className="section-padding bg-secondary/20"><div className="container-narrow"><div className="text-center max-w-3xl mx-auto mb-16"><h2 className="heading-lg mb-4">A clear record for <span className="text-gradient-gold">creative work</span></h2><p className="body-lg">Explore a complete registration journey, designed around your work and the information you need to review.</p></div><div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-6">{features.map(({icon:Icon,title,description})=><article key={title} className="bg-card border border-border rounded-2xl p-7 card-hover"><Icon aria-hidden="true" className="text-accent mb-5 h-8 w-8"/><h3 className="text-xl font-semibold mb-3">{title}</h3><p className="text-muted-foreground">{description}</p></article>)}</div><p className="text-center text-muted-foreground mt-10">This interactive demo does not issue certificates or create legal evidence.</p></div></section>}
