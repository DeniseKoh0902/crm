# Group report corrections ("CBSE AA (2).pdf")

This file lists what must change in the group report before submission. **The PDF itself is not edited here**; the group applies these changes in the report source. Page numbers refer to the PDF.

| ID | Page(s) | Report section | What the report says or contains | Problem | Required correction |
|---|---|---|---|---|---|
| RC1 | 11–12 | Component diagrams | Placeholders | No real diagrams | Draw component diagrams for both apps: Spring (beans and interfaces per module) and OSGi (bundles, exported packages, DS services). Use `dual-application-architecture.md` |
| RC2 | 13 | 6 Development details, "Integration approach" | "the Spring Boot application starts an embedded OSGi framework and obtains module services from its registry" | Gives one hybrid app, not two complete apps. Contradicts the lecturer: "the same app … developed using two different frameworks" | Rewrite: two independent applications (Spring Boot and Felix OSGi) implementing the same requirements, with separate databases. Explain the shared requirements and test IDs (`dual-application-architecture.md` sections 1–2) |
| RC3 | 6–10 | 5.1 Use cases | Use cases as text only | No use-case diagrams | Add a use-case diagram per module (actors and use cases from `use-case-catalogue.md`) |
| RC4 | 13–16 | 7 Code, application and screenshots | "The code below is a proposed sample. Replace it with the working code." | Not taken from the real code; some describe the embedded approach | Replace with real excerpts from both apps once implemented, or label them clearly as illustrative |
| RC5 | 16–18 | Testing | Test cases with the "actual result" column blank | No evidence yet | Fill in only from tests actually run, with evidence in `test-evidence/`. Never invent results |
| RC6 | 8 | M2 use case "View sales forecast report" | Sums estimated value weighted by score | Not implemented; no estimated-value field exists | Keep it as a requirement; state the data source chosen in G12; mark it implemented only when it is |
| RC7 | 6 | Scope | Google integration is "optional, and is not assessed" | Not confirmed by the lecturer; Gmail is the only email channel in the existing CRM | Replace with the lecturer's answer to L1 (and L2 for weather). Until then: "PENDING LECTURER CONFIRMATION" |
| RC8 | 5 | Group information | Group leader "[fill in]"; task distribution "proposed, to be confirmed" | Incomplete | Fill in after G14 |
| RC9 | 19 | Conclusion and references | Conclusion placeholder | Incomplete | Write the conclusion after implementation and testing |
| RC10 | 18 | Section numbering | Goes from 8 Testing to 10 Comparison | Section 9 (live demonstration) is missing | Add section 9 (demonstration plan for both apps) or renumber |
| RC11 | 1, 19 | Existing app and references | Existing app credited as "NA-Anthony/crm (MIT License)" | The upstream source is `wp-ahmed/crm`. Its README mentions MIT, but neither repository has a LICENSE file (see `NOTICE`) | Credit the original author and repository; describe the licence as "README states MIT; no LICENSE file" unless the group confirms otherwise |
| RC12 | 7–8 | M2 actors | "Employee" is the only actor for board, move, outcome and convert | In the implementation managers can also use these (and see all leads) | Add Manager as an actor, as in `use-case-catalogue.md` M2-UC02…04 |
| RC13 | 6 | M1 page access | Listed as "[Existing] … role and page access" | Partial: `url/all.html` posts to `/admin/roles`, which does not exist | Describe it as partially implemented (M1-UC10) |

The functional status of every use case is in `application-parity-matrix.md`. The report should not describe any feature as implemented unless that matrix says IMPLEMENTED with evidence.
