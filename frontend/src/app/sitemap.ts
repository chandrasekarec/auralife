import type { MetadataRoute } from "next";
import { publicSiteConfig } from "./public-site-config";

const publicPaths = [
  "/",
  "/about",
  "/practitioner-profile",
  "/conditions",
  "/healing-support",
  "/healing-support/physical-wellbeing",
  "/healing-support/psychological-wellbeing",
  "/healing-support/mental-wellbeing",
  "/healing-support/relationship-family",
  "/healing-support/spiritual-wellbeing",
  "/chakras",
  "/pranic-healing",
  "/meditation-on-twin-hearts",
  "/book",
  "/privacy",
  "/terms",
  "/wellness-disclaimer",
  "/cancellation",
  "/programs/diabetes",
  "/programs/cardiac-bypass-support",
  "/programs/knee-joint-pain",
  "/programs/parental-couple",
  "/programs/financial-healing",
  "/programs/adhd-addiction",
  "/programs/free-sample",
];

export default function sitemap(): MetadataRoute.Sitemap {
  return publicPaths.map((path) => ({
    url: new URL(path, publicSiteConfig.siteUrl).toString(),
    changeFrequency: path === "/" ? "weekly" : "monthly",
    priority: path === "/" ? 1 : 0.7,
  }));
}
