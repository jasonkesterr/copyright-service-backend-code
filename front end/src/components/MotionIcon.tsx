import { useEffect, useRef } from "react";
import { FileText, Upload, CheckCircle } from "lucide-react";
import file from "@/motion/file-text.json";
import upload from "@/motion/upload.json";
import check from "@/motion/check-circle.json";

type Player = { totalFrames: number; play(): void; pause(): void; goToAndStop(frame: number, isFrame: boolean): void; destroy(): void; addEventListener(event: string, fn: () => void): void };
declare global { interface Window { lottie?: {loadAnimation(options: {container: Element; renderer: string; loop: boolean; autoplay: boolean; animationData: object}): Player} } }
const data = {file, upload, check};
const fallbacks = {file: FileText, upload: Upload, check: CheckCircle};
export default function MotionIcon({name}: {name: keyof typeof data}) {
  const ref = useRef<HTMLSpanElement>(null);
  const Fallback = fallbacks[name];
  useEffect(() => {
    const container = ref.current;
    if (!container || !window.lottie) return;
    const media = matchMedia("(prefers-reduced-motion: reduce)");
    let ready = false, visible = false, completed = false;
    const player = window.lottie.loadAnimation({container, renderer:"svg",loop:false,autoplay:false,animationData:structuredClone(data[name])});
    const update = () => {
      if (!ready) return;
      if(media.matches) {player.goToAndStop(Math.max(0,player.totalFrames-1),true);completed=true;}
      else if(visible && !document.hidden && !completed) player.play();
      else player.pause();
    };
    player.addEventListener("DOMLoaded", () => {ready=true;container.parentElement?.classList.add("motion-ready");update();});
    player.addEventListener("complete", () => {completed=true;});
    const observer = new IntersectionObserver(([entry]) => {visible=entry.isIntersecting;update();},{threshold:.35});
    observer.observe(container);
    media.addEventListener("change",update);document.addEventListener("visibilitychange",update);
    return () => {observer.disconnect();media.removeEventListener("change",update);document.removeEventListener("visibilitychange",update);player.destroy();container.parentElement?.classList.remove("motion-ready");};
  }, [name]);
  return <span className="motion-icon" aria-hidden="true"><Fallback className="motion-fallback"/><span ref={ref} className="motion-player"/></span>;
}
