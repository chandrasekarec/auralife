import type { ReactNode } from "react";
import GlobalFooter from "../global-footer";
import "../global-footer.css";

export default function PublicLayout({ children }: { children: ReactNode }) {
  return (
    <>
      {children}
      <GlobalFooter />
    </>
  );
}
