import type { ReactNode } from "react";
import GlobalFooter from "../global-footer";
import PublicHeader from "../public-header";
import "../global-footer.css";

export default function PublicLayout({ children }: { children: ReactNode }) {
  return (
    <>
      <PublicHeader />
      {children}
      <GlobalFooter />
    </>
  );
}
