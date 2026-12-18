"use client";

import { useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { ArrowRight, Flower2, Menu, X } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "./language-provider";
import ThemeSelector from "./theme-selector";

export default function PublicHeader() {
  const { t } = useLanguage();
  const pathname = usePathname();
  const [openMenuPath, setOpenMenuPath] = useState<string | null>(null);
  const menuOpen = openMenuPath === pathname;

  const activeKey = pathname === "/about"
    ? "about"
    : pathname === "/conditions"
      ? "conditions"
      : pathname === "/healing-support" || pathname.startsWith("/healing-support/")
        ? "healing-support"
        : pathname === "/chakras"
          ? "chakras"
          : pathname === "/meditation-on-twin-hearts"
            ? "meditation-on-twin-hearts"
            : pathname.startsWith("/programs/")
              ? "programs"
              : pathname === "/book"
                ? "book"
                : "";

  const links = [
    { key: "about", href: "/about", label: t.navAbout, accessibleName: t.about },
    { key: "programs", href: "/#packages", label: t.navPrograms, accessibleName: t.programs },
    { key: "conditions", href: "/conditions", label: t.navConditions, accessibleName: t.conditions },
    { key: "healing-support", href: "/healing-support", label: t.navHealingSupport, accessibleName: t.navHealingSupport },
    { key: "chakras", href: "/chakras", label: t.chakras, accessibleName: t.chakras },
    { key: "meditation-on-twin-hearts", href: "/meditation-on-twin-hearts", label: t.navMeditationTwinHearts, accessibleName: t.navMeditationTwinHearts },
    { key: "faq", href: "/#faq", label: t.navFaq, accessibleName: t.faqTitle },
  ];

  return (
    <>
      <div className="topbar">
        <div className="container topbar-inner">
          <span className="private-note">{t.privatePractice}</span>
          <div className="topbar-actions">
            <ThemeSelector />
            <LanguageSwitcher />
          </div>
        </div>
      </div>
      <nav className="nav" aria-label={t.mainNavigation}>
        <div className="container nav-inner">
          <Link className="brand" href="/" aria-label={t.homeLinkLabel}>
            <span className="brand-mark"><Flower2 size={23} aria-hidden="true" /></span>
            <span><span className="brand-name">AuraLife</span><span className="brand-sub">{t.holisticTherapy}</span></span>
          </Link>
          <div className="nav-mobile-actions">
            <Link className="btn btn-primary nav-mobile-book" href="/book" aria-label={t.bookHealing}>
              {t.bookDemoShort}<ArrowRight size={14} aria-hidden="true" />
            </Link>
            <button
              className="nav-menu-toggle"
              type="button"
              aria-expanded={menuOpen}
              aria-controls="primary-navigation"
              aria-label={menuOpen ? t.closeMenu : t.openMenu}
              onClick={() => setOpenMenuPath(menuOpen ? null : pathname)}
            >
              {menuOpen ? <X size={19} aria-hidden="true" /> : <Menu size={19} aria-hidden="true" />}
            </button>
          </div>
          <div className={`nav-links${menuOpen ? " open" : ""}`} id="primary-navigation">
            {links.map(({ key, href, label, accessibleName }) => (
              <Link
                key={key}
                href={href}
                aria-label={accessibleName}
                aria-current={activeKey === key ? "page" : undefined}
                className={activeKey === key ? "active" : undefined}
                onClick={() => setOpenMenuPath(null)}
              >
                {label}
              </Link>
            ))}
            <Link href="/register" onClick={() => setOpenMenuPath(null)}>{t.navRegister}</Link>
            <Link href="/login" onClick={() => setOpenMenuPath(null)}>{t.login}</Link>
            <Link
              className={`btn btn-primary nav-primary${activeKey === "book" ? " active" : ""}`}
              href="/book"
              aria-label={t.bookHealing}
              aria-current={activeKey === "book" ? "page" : undefined}
              onClick={() => setOpenMenuPath(null)}
            >
              {t.navBook}<ArrowRight size={15} aria-hidden="true" />
            </Link>
          </div>
        </div>
      </nav>
    </>
  );
}
