import serviceWritten from "@/assets/service images/service images/WRITTEN WORK.png";
import serviceMusic from "@/assets/service images/service images/MUSIC AND AUDIOS.png";
import serviceSoftware from "@/assets/service images/service images/SOFTWARES AND CODE.png";
import servicePhotography from "@/assets/service images/service images/PHOTOGRAPH.png";
import serviceArtwork from "@/assets/service images/service images/ARTWORK & DESIGN.png";
import serviceFilm from "@/assets/service images/service images/FILM AND VIDEO.png";
import serviceAcademic from "@/assets/service images/service images/ACADEMIC WORKS.png";
import serviceBusiness from "@/assets/service images/service images/CORPORATE.png";

const ServicesSection = () => {
  const services = [
    {
      image: serviceWritten,
      title: "Written Works",
      description: "Books, manuscripts, scripts, articles, blogs, and literary content",
    },
    {
      image: serviceMusic,
      title: "Music & Audio",
      description: "Songs, compositions, podcasts, sound recordings, and jingles",
    },
    {
      image: serviceSoftware,
      title: "Software & Code",
      description: "Source code, applications, websites, and digital products",
    },
    {
      image: servicePhotography,
      title: "Photography",
      description: "Photos, digital images, stock images, and visual content",
    },
    {
      image: serviceArtwork,
      title: "Artwork & Design",
      description: "Illustrations, graphics, logos, and creative designs",
    },
    {
      image: serviceFilm,
      title: "Film & Video",
      description: "Movies, documentaries, animations, and video content",
    },
    {
      image: serviceAcademic,
      title: "Academic Works",
      description: "Research papers, theses, dissertations, and educational content",
    },
    {
      image: serviceBusiness,
      title: "Business IP",
      description: "Business plans, proposals, presentations, and corporate content",
    },
  ];

  return (
    <section id="services" className="section-padding bg-background relative overflow-hidden">
      {/* Background decorations */}
      <div className="absolute top-1/4 left-0 w-96 h-96 bg-accent/5 rounded-full blur-3xl -translate-x-1/2" />
      <div className="absolute bottom-1/4 right-0 w-96 h-96 bg-accent/5 rounded-full blur-3xl translate-x-1/2" />

      <div className="container-narrow relative z-10">
        <div className="text-center max-w-3xl mx-auto mb-16">
          <h2 className="heading-lg mb-4">
            What We <span className="text-gradient-gold">Protect</span>
          </h2>
          <p className="body-lg">
            Eight kinds of creative work. One registration form, with no category selection required to begin.
          </p>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
          {services.map((service, index) => (
            <div
              key={index}
              className="group relative overflow-hidden rounded-2xl bg-card border border-border hover:border-accent/50 transition-all duration-500 card-hover"
            >
              <div className="aspect-square overflow-hidden">
                <img
                  loading="lazy"
                  width="400" height="400"
                  src={service.image}
                  alt={service.title}
                  className="w-full h-full object-cover group-hover:scale-110 transition-transform duration-500"
                />
              </div>
              <div className=" inset-0 bg-gradient-to-t from-background via-background/60 to-transparent opacity-90" />
              <div className=" bottom-0 left-0 right-0 p-6">
                <h3 className="font-display text-lg font-semibold text-foreground mb-2 group-hover:text-accent transition-colors">
                  <a href={"/new?group="+index}>{service.title} →</a>
                </h3>
                <p className="text-sm text-muted-foreground leading-relaxed">
                  {service.description}
                </p>
              </div>
            </div>
          ))}
        </div>

        <div className="text-center mt-10"><a className="primary-link" href="/new">Start a registration</a></div>

        {/* Copyright Certificate Info */}
        <div className="mt-16 grid md:grid-cols-2 gap-8">
          <div className="p-8 bg-card rounded-2xl border border-border">
            <h3 className="font-display text-xl font-semibold text-accent mb-4">Copyright Digital Certificate</h3>
            <p className="text-muted-foreground text-sm mb-4">
              The demo certificate preview brings together these details:
            </p>
            <ul className="space-y-2 text-sm text-muted-foreground">
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Title of the work
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Name of the creator/owner
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Date & time of deposit
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Unique reference ID
              </li>
            </ul>
          </div>
          <div className="p-8 bg-card rounded-2xl border border-border">
            <h3 className="font-display text-xl font-semibold text-accent mb-4">Priority Evidence</h3>
            <p className="text-muted-foreground text-sm mb-4">
              Examples of contexts for evidence records (no legal evidence is issued by this demo):
            </p>
            <ul className="space-y-2 text-sm text-muted-foreground">
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                US DMCA Takedown Notices
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                EU & UK infringement actions
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Social media takedowns
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Amazon, YouTube, Instagram & Facebook IP claims
              </li>
              <li className="flex items-center gap-2">
                <span className="w-1.5 h-1.5 rounded-full bg-accent" />
                Trademark opposition / brand misuse disputes
              </li>
            </ul>
          </div>
        </div>
      </div>
    </section>
  );
};

export default ServicesSection;
