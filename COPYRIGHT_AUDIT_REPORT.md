# AuraLife Copyright and IP Compliance Audit Report

Audit date: 2026-12-12

## Scope and limitations

This is an evidence-based repository audit, not a legal opinion or legal clearance. It inspected the frontend, backend, database migrations, public files, and dependency manifests visible in the workspace. It did not access production database records, production secrets, private media, or third-party account/license records.

No files were deleted or modified for this audit.

## 1. Executive summary

- **Overall risk:** MEDIUM. The project has useful Pexels source documentation for many photographs, but several public media files lack source/license evidence.
- **Suspected unauthorized copyrighted material:** None identified in static repository evidence.
- **Unknown-source media:** Four image assets lack source/license evidence in repository documentation.
- **Potential trademark/brand issues:** `Pranic Healing`, `Master Choa Kok Sui`, `Master Choa Kok Sui`-attributed teachings, and AuraLife's use of these terms require review against current trademark/permission records. No static copied third-party article or testimonial was identified.
- **Frontend dependencies:** 436 package entries are recorded in `frontend/package-lock.json`; the lockfile shows a mixture of MIT, Apache-2.0, LGPL-3.0-or-later, MPL-2.0, ISC, BSD, Blue Oak, and CC-family package metadata.
- **Backend dependencies:** Maven dependency resolution succeeded. Spring, logging, database, validation, security, API, and test libraries are third-party dependencies with multiple permissive/open-source license families.
- **Attribution/redistribution gap:** The repository does not contain a generated THIRD_PARTY_NOTICES or license bundle for frontend or backend distributions.

## 2. Total assets inspected

| Category | Count | Evidence |
|---|---:|---|
| Raster and vector files under `frontend/public` | 18 | 13 image files and 5 scaffold SVG files |
| Frontend image assets in `frontend/public/images` | 13 | Listed in [frontend/public/images/README.md](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/README.md) |
| Public frontend SVG files | 5 | `file.svg`, `globe.svg`, `next.svg`, `vercel.svg`, `window.svg` |
| Fonts used by application code | 2 families | Inter and Playfair Display in [frontend/src/app/layout.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/layout.tsx) |
| Icon library package | 1 | `lucide-react` in [package.json](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/package.json) |
| Frontend lockfile package entries | 436 | `frontend/package-lock.json` |
| Backend SQL migration resources | 22 | `backend/src/main/resources/db/migration/V1__users_and_roles.sql` through `V22__thursday_healing_camp.sql` |
| Backend application resources | 5 | 4 YAML files and one Spring metadata JSON file |
| Backend Java source files reviewed | 26 | `backend/src/main/java` and tests; no copied third-party source header or notice was identified |
| Public/dynamic pages reviewed | 16 public or account routes plus the admin route | Route files under `frontend/src/app` |
| External media URLs in static frontend source | 0 | No static image/video/audio URL or iframe embed was found |

## 3. Image and media inventory

### 3.1 Assets with documented Pexels source evidence

The following findings are **CLEAR** only to the extent that Pexels source/usage documentation is accurate and the project retains the license terms applicable at the time of use. Pexels attribution is generally optional, but proof of commercial permission should still be retained by the owner.

| Asset | Exact path | Evidence | Classification |
|---|---|---|---|
| Chakra seated meditation cutout | [frontend/public/images/chakra-human-meditation.png](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/chakra-human-meditation.png) | README names Katya Alagich, Pexels photo 3822583, Pexels page URL, and states Pexels-license use. Used at [frontend/src/app/chakra-visualization.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/chakra-visualization.tsx) and [frontend/src/app/(public)/pranic-healing/page.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/pranic-healing/page.tsx). | CLEAR |
| Cosmic chakra poster | [frontend/public/images/chakra-cosmic-poster.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/chakra-cosmic-poster.jpg) | README identifies Pexels photo 3822583. Used at [frontend/src/app/(public)/chakras/page.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/chakras/page.tsx). | CLEAR |
| Twin Hearts hero | [frontend/public/images/twin-hearts-hero.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-hero.jpg) | README identifies Pexels photo 3822114. Used at [frontend/src/app/(public)/meditation-on-twin-hearts/page.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/meditation-on-twin-hearts/page.tsx). | CLEAR |
| Twin Hearts energy centers | [frontend/public/images/twin-hearts-energy-centers.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-energy-centers.jpg) | README identifies Pexels photo 3822906. Used on the Twin Hearts page. | CLEAR |
| Twin Hearts preparation | [frontend/public/images/twin-hearts-preparation.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-preparation.jpg) | README identifies Pexels photo 7353021. Used on the Twin Hearts page. | CLEAR |
| Relationship and family | [frontend/public/images/relationship-family.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/relationship-family.jpg) | README identifies Pexels photo 7353021. Used at [frontend/src/app/(public)/healing-support/data.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/healing-support/data.ts). | CLEAR |
| Earth blessing | [frontend/public/images/twin-hearts-earth-blessing.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-earth-blessing.jpg) | README identifies Pexels photo 13865894. Used on the Twin Hearts page. | CLEAR |
| Spiritual wellbeing | [frontend/public/images/spiritual-wellbeing.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/spiritual-wellbeing.jpg) | README identifies Pexels photo 13865894. Used in healing-support data. | CLEAR |
| Psychological wellbeing | [frontend/public/images/psychological-wellbeing.jpg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/psychological-wellbeing.jpg) | README identifies Pexels photo 8560443. Used in healing-support data. | CLEAR |

The README also attributes the cutout and each replacement photo by Pexels photo ID. The repository does not preserve original downloads, the Pexels license text, or download receipts. These records should be added for stronger evidence.

### 3.2 Unknown-source media

| Asset | Exact path | Evidence | Classification |
|---|---|---|---|
| Home sanctuary | [frontend/public/images/home-sanctuary.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/home-sanctuary.avif) | Referenced by [frontend/src/app/globals.css](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/globals.css); absent from the Pexels README and no source/license metadata found. | MEDIUM |
| Physical wellbeing | [frontend/public/images/physical-wellbeing-new.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/physical-wellbeing-new.avif) | Referenced in [frontend/src/app/(public)/healing-support/data.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/healing-support/data.ts); absent from README. | MEDIUM |
| Mental wellbeing | [frontend/public/images/mental-wellbeing.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/mental-wellbeing.avif) | Referenced in healing-support data; absent from README. | MEDIUM |
| Twin Hearts visualization | [frontend/public/images/twin-hearts-visualization.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-visualization.avif) | Referenced by [frontend/src/app/(public)/meditation-on-twin-hearts/page.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/(public)/meditation-on-twin-hearts/page.tsx); absent from README. It may be original or derived, but this is not documented. | MEDIUM |

No AI-generation prompt or AI-provider provenance was found for any asset. The project must not assume AI-generated or publicly available files are free of copyright restrictions.

### 3.3 SVG and scaffold-brand assets

| Asset | Exact path | Evidence | Classification |
|---|---|---|---|
| Next.js logo | [frontend/public/next.svg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/next.svg) | Default Next.js scaffold asset; no local attribution/license record. No static source reference found. | LOW |
| Vercel logo | [frontend/public/vercel.svg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/vercel.svg) | Default Vercel scaffold asset; no local attribution/license record. No static source reference found. | LOW |
| file.svg | [frontend/public/file.svg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/file.svg) | Default Next.js scaffold asset; unused by static source searches. | LOW |
| globe.svg | [frontend/public/globe.svg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/globe.svg) | Default Next.js scaffold asset; unused by static source searches. | LOW |
| window.svg | [frontend/public/window.svg](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/window.svg) | Default Next.js scaffold asset; unused by static source searches. | LOW |

No static video, GIF, MP3, WAV, MP4, WebM, or external image/audio URL was found in repository source. Browser recording audio is runtime-generated and has no saved media file in the repository.

## 4. Content and branding audit

### 4.1 Static content review

- No static testimonial or customer quote was found in frontend source or SQL seed migrations. The testimonials feature is database-backed: the schema is at [backend/src/main/resources/db/migration/V9__testimonials_settings_and_media.sql](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/resources/db/migration/V9__testimonials_settings_and_media.sql), and the admin review/publish flow is at [frontend/src/app/admin/page.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/admin/page.tsx).
- The database migration seed contains original short FAQ, chakra, condition, and program descriptions. No copied-source comment or third-party source URL was found in those SQL files.
- Frontend copy describes Pranic Healing, chakras, and Meditation on Twin Hearts as traditional or spiritual concepts. The copy appears original to the repository, but one section explicitly attributes the Twin Hearts method to teachings of Master Choa Kok Sui at [frontend/src/app/twin-hearts-copy.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/twin-hearts-copy.ts).
- No static article reproduction or unattributed article text was identified.

### 4.2 Trademark and brand concerns

| Finding | Exact evidence | Classification |
|---|---|---|
| `AuraLife` brand use | The name is used consistently in the package metadata, page metadata, footer, public header, and `© 2026 AuraLife Wellness` at [frontend/src/app/i18n.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/i18n.ts). Ownership/search evidence and trademark registration are not recorded. | MEDIUM |
| Pranic Healing terminology | Used extensively as a service category and practice name, e.g. [frontend/src/app/pranic-healing-copy.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/pranic-healing-copy.ts). No trademark clearance or usage guidance is documented. | MEDIUM |
| Meditation on Twin Hearts terminology | Used as a named practice and page title in [frontend/src/app/twin-hearts-copy.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/twin-hearts-copy.ts). No usage permission or proprietary-rights notice is documented. | MEDIUM |
| Master Choa Kok Sui attribution | The site states the method is associated with the Master and describes his teachings. No permission, citation, or licensed third-party text source is documented. | MEDIUM |
| Next.js/Vercel scaffold marks | `next.svg` and `vercel.svg` are present in public assets. No usage is present in static source, but public serving and brand usage should be reviewed. | LOW |

## 5. Frontend license audit

### 5.1 Direct and lockfile dependencies

- Direct frontend dependencies: Next.js, React, React DOM.
- Direct frontend development dependencies: Tailwind CSS/Turbopack, ESLint, Next ESLint config, TypeScript, and React/Node types.
- Evidence: [frontend/package.json](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/package.json).
- `lucide-react` is imported throughout frontend code but is declared in [package.json](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/package.json), not `frontend/package.json`. Its lockfile metadata is ISC.
- 436 package entries are present in `frontend/package-lock.json`.
- License metadata observed in the lockfile:
  - MIT: 344 entries
  - Apache-2.0: 33
  - LGPL-3.0-or-later: 10
  - ISC: 16
  - MPL-2.0: 13
  - BSD-2-Clause: 7
  - BSD-3-Clause: 2
  - BlueOak-1.0.0: 3
  - Other or combined license metadata: Apache/LGPL/MIT combinations, CC-BY-4.0, CC0-1.0, 0BSD

### 5.2 Third-party UI and scripts

- Lucide icons: ISC package metadata. The local package has [node_modules/lucide-react/LICENSE](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/node_modules/lucide-react/LICENSE).
- React: MIT license metadata and local `node_modules/react/LICENSE`.
- Next.js: MIT.
- TypeScript: Apache-2.0.
- Tailwind CSS and Turbopack packages: MIT metadata.
- Fonts: Inter and Playfair Display are loaded through `next/font/google` in [frontend/src/app/layout.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/layout.tsx). No local OFL license file or generated-font attribution bundle was identified.
- Theme bootstrap: first-party script in [frontend/src/app/themes.ts](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/themes.ts); no third-party script license issue was identified.
- No external analytics, advertising, font CDN, or third-party JavaScript tag was found.

### 5.3 Attribution findings

| Risk | Finding | Exact evidence |
|---|---|---|
| LOW | No repository-level notice inventory exists for MIT, ISC, BSD, Apache, MPL, or LGPL dependencies. | `frontend/package-lock.json`; no THIRD_PARTY_NOTICES file found |
| MEDIUM | LGPL/BSD/MPL/CC package entries require automated license review and a redistribution notice workflow. | License counts and entries in `frontend/package-lock.json` |
| MEDIUM | Font license files and attribution are not preserved locally. | `next/font/google` in [frontend/src/app/layout.tsx](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/layout.tsx) |
| LOW | `lucide-react` is declared outside the frontend manifest, which weakens dependency audit reproducibility. | [package.json](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/package.json) versus [frontend/package.json](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/package.json) |

## 6. Backend license audit

Evidence: [backend/pom.xml](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/pom.xml).

The dependency tree resolves Spring Boot 4.2.0 and its associated web, actuator, JDBC/JPA, security, OAuth2, validation, mail, Jackson, Flyway, PostgreSQL, Hibernate, H2, Testcontainers, Springdoc/OpenAPI, Swagger UI, and webjar dependencies.

Primary known license groups include:

- Apache-2.0: Spring Framework/Boot, PostgreSQL JDBC (BSD-style in practice), Flyway Community, Micrometer, Log4j API, Tomcat, Hibernate Validator, Jackson, Springdoc/OpenAPI, Swagger, Commons Lang.
- EPL-1.0/EPL-2.0 or dual notice: Logback, Jakarta APIs, Hibernate, Angus Mail/Activation, H2, depending on the exact artifact/version.
- LGPL-2.1/3.0 or dual notice: some logging and framework artifacts; Hibernate historically has LGPL notices for some distributions.
- MIT: Testcontainers and JUnit ecosystem components.
- Bouncy Castle, Nimbus, and JSON ecosystem artifacts may carry distinct notices where resolved transitively.

The Maven tree alone does not prove each resolved artifact's exact license. No THIRD_PARTY_LICENSES or NOTICE bundle exists in `backend/target/classes/META-INF`, `backend/src/main/resources`, or the repository root.

### Backend findings

| Risk | Finding | Exact evidence |
|---|---|---|
| MEDIUM | Maven license inventory is not committed or generated. | [backend/pom.xml](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/pom.xml) |
| LOW | NOTICE/attribution text for embedded Spring Boot, Swagger UI, webjars, H2, and other libraries is not preserved. | Maven runtime packaging and [backend/src/main/resources](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/resources) |
| CLEAR | No copied third-party Java source header or unacknowledged embedded source file was identified. | `backend/src/main/java/com/auralife` |
| CLEAR | No third-party media or font assets were found in backend resources. | `backend/src/main/resources` |
| LOW | Database migrations contain only AuraLife schema/content seeds and no third-party SQL attribution. | [backend/src/main/resources/db/migration](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/backend/src/main/resources/db/migration) |

## 7. Asset ownership evidence

The only meaningful asset provenance documentation is [frontend/public/images/README.md](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/README.md).

Missing evidence:

- Original source files or download receipts for all four unknown assets.
- Download dates and retained Pexels license text for Pexels assets.
- Photographer attribution for Pexels assets other than Katya Alagich, even if attribution is not contractually required.
- AI prompts, AI service terms, or a statement that no AI asset is used.
- Change history and original-to-derived-file relationship for the chakra cutout and edited poster.
- Commercial-use permission records for downloaded assets.
- Asset register for public SVG files.

## 8. Suspected copyright issues

No static file or source snippet is sufficient to identify an unauthorized copy with certainty. The following items are not suspected unauthorized copying but are compliance risks:

1. Four public photographs with unknown source/license evidence (MEDIUM).
2. Public Next.js/Vercel scaffold SVG assets with no retained license/brand documentation (LOW).
3. Google-hosted-font workflow with no local license bundle (MEDIUM/LOW).
4. Missing third-party dependency notice bundles (LOW/MEDIUM).

## 9. Page-by-page findings

| Route/page | Exact findings |
|---|---|
| `/` | Uses `home-sanctuary.avif` in [frontend/src/app/globals.css](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/src/app/globals.css) (MEDIUM unknown source), Lucide icons (ISC; dependency), Inter/Playfair fonts (license bundle missing), and database/API content (dynamic IP evidence not visible statically). |
| `/about` | Original AuraLife text and practitioner profile; no static third-party copied content identified. |
| `/pranic-healing` | Uses chakra cutout Pexels photo 3822583 (CLEAR source evidence) and Pranic Healing terminology (MEDIUM trademark review). |
| `/meditation-on-twin-hearts` | Uses five Pexels assets documented by README and one unknown AVIF visualization (MEDIUM). Uses Master Choa Kok Sui attribution (MEDIUM trademark/citation review). |
| `/chakras` | Uses Pexels photo 3822583 cosmic poster (CLEAR source evidence). Interactive illustrations are authored SVG/CSS in the repository. |
| `/healing-support` | Uses four Pexels-documented or partially unknown category photos. Unknown: physical AVIF and mental AVIF (MEDIUM); Pexels-documented: psychological, relationship, spiritual (CLEAR). |
| `/healing-support/[category]` | Reuses category images and category-specific content. No separate media source differs. |
| `/conditions` | Dynamic backend seed descriptions. No static third-party copying found. |
| `/programs/[slug]` | Dynamic backend seed descriptions. No static third-party copying found. |
| `/practitioner-profile` | Practitioner identity and first-party text only. |
| `/book` | Lucide icons and browser microphone recording; runtime WebM/WAV/MP4 audio is created by the browser, not stored as a repository asset. |
| `/cancellation`, `/privacy`, `/terms`, `/wellness-disclaimer` | First-party legal content. No third-party notice or license text copy identified. |
| `/login`, `/register` | Lucide icons and custom CSS. No media or external script issue found. |
| `/admin` | Lucide icons, database-driven testimonials and content. Testimonials require consent/source retention at publish time. |
| Backend API | Third-party framework dependencies require notices. No media or copied source files identified. |

## 10. Recommended replacement assets

No asset should be replaced until rights evidence is obtained or approved. Replacement candidates, only if ownership or permission cannot be proven:

1. [frontend/public/images/home-sanctuary.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/home-sanctuary.avif)
2. [frontend/public/images/physical-wellbeing-new.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/physical-wellbeing-new.avif)
3. [frontend/public/images/mental-wellbeing.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/mental-wellbeing.avif)
4. [frontend/public/images/twin-hearts-visualization.avif](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/twin-hearts-visualization.avif)

Safer replacement sources would be assets with retained license proof, original commissioned artwork, or self-created assets with prompts and creation records. The default Next/Vercel SVG files should be removed only as a cleanup step after confirming they are unused.

## 11. Required attribution and notice actions

The following are recommended, subject to legal review:

1. Add a complete `ASSET_LICENSES.md` or expand [frontend/public/images/README.md](/C:/Users/ChandrasekarPalanian/Work/AuraLife/auralife/frontend/public/images/README.md) with: source URL, author/creator, download date, exact license URL/version, commercial-use proof, original file, modifications, prompt/provider for AI art, and review expiration.
2. Generate and commit `THIRD_PARTY_NOTICES.md` for frontend production dependencies.
3. Generate and commit `backend/THIRD_PARTY_NOTICES.md` or equivalent NOTICE bundle from the resolved Maven dependency tree.
4. Retain OFL license text for Inter and Playfair Display and other bundled/generated font files.
5. Record attribution notices for Lucide, Next.js, React, and Spring ecosystem dependencies where required by the exact distributions and notices.
6. Before retaining the Master Choa Kok Sui and Twin Hearts references, obtain trademark/use guidance from current rights holders or qualified counsel.
7. Obtain AuraLife trademark clearance/search evidence and document ownership or authorized use of the AuraLife name and logo.
8. Add a testimonial publication workflow requirement that the approval record includes consent, identity display permissions, and source.

## 12. Deployment recommendations

Until the MEDIUM findings are resolved:

- **Do not claim legal clearance for the unknown-origin assets.**
- Keep deployment blocked if the organization's policy requires copyright evidence for each public asset.
- Do not alter existing assets or production data before owner approval.
- Preserve Pexels README and source records in the repository.
- Add a dependency notice build step so production bundles expose exact third-party notices.
- Perform a current trademark clearance search for `AuraLife`, `Pranic Healing`, `Meditation on Twin Hearts`, and attributed Master Choa Kok Sui terms.
- Re-run a license/dependency audit after dependency upgrades.
- Re-audit production database testimonials and media tables before publication; static repository inspection cannot verify database records.

## 13. Final risk summary

| Classification | Count |
|---|---:|
| HIGH | 0 static findings, but legal review is still required before clearance |
| MEDIUM | 4 unknown-source images, 1 font evidence gap, 1 manifest gap, trademark/brand review findings, dependency notice gaps |
| LOW | 5 default/public scaffold SVG files, missing generated notice bundles, testimonial evidence process improvement |
| CLEAR | 9 Pexels-assets with README source evidence, no copied static content identified, backend Java/media resources did not reveal third-party source copying |
