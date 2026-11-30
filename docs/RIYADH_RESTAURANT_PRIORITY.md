# Riyadh restaurant importance registry / سجل أهمية مطاعم الرياض

## Purpose / الهدف

This registry defines **brand importance**, separately from restaurant density. It is used by Riyadh restaurant-hotspot discovery to prefer clusters containing verified, high-priority restaurant brands over a closer cluster made up only of low-priority or unclassified places.

هذا السجل يحدد **أهمية العلامة التجارية** بشكل مستقل عن كثافة المطاعم. يُستخدم في اكتشاف تجمعات مطاعم الرياض لتفضيل التجمعات التي تضم علامات معروفة وموثقة على تجمع أقرب يتكون فقط من مطاعم منخفضة الأولوية أو غير مصنفة.

## Non-negotiable rules / قواعد إلزامية

- Keep every physical branch as its own place record with its own verified coordinates. A brand entry is not a branch.
- Match branches only through a verified source brand name, exact normalized alias, or an explicit manual verification. Never assign a brand from fuzzy similarity alone.
- Do not fabricate branches, coordinates, ratings, popularity, or order counts.
- Public branch presence is not proof of live delivery demand. Actual order activity may influence ranking only when supplied by a permitted, verified order-data source.
- Keep this importance score separate from cluster density, compactness, and distance.
- A cluster with one verified Tier 1/2/3 brand can qualify as an important cluster; additional verified branches and distinct important brands increase its score.
- Distance remains a secondary factor, not the dominant factor. Therefore, a cluster 3 km away containing multiple verified priority brands can outrank a cluster 1 km away containing only unclassified/low-priority restaurants, as requested. Apply sensible operational bounds and do not route to stale, inactive, or unverifiable places.
- If a branch cannot be linked confidently to a registered brand, leave it unclassified until verified.

## Priority tiers / درجات الأهمية

Tier 1 — Very high importance / الفئة الأولى — أهمية وشهرة عالية جدًا  
Initial high-priority candidate brands named or accepted for Riyadh. These are ranking candidates; branch-level matching must still be verified.

| English name | الاسم العربي |
|---|---|
| McDonald's | ماكدونالدز |
| Kudu | كودو |
| Bayt Al Shawarma | بيت الشاورما |
| Shawarmer | شاورمر |
| Albaik | البيك |
| Mama Noura | ماما نورة |
| Al Romansiah | الرومانسية |
| Shawaya Al Khaleej | شواية الخليج |
| KFC | كنتاكي |
| Herfy | هرفي |
| Burger King | برجر كنج |
| Al Tazaj | الطازج |

Tier 2 — Medium/high importance / الفئة الثانية — شهرة متوسطة إلى عالية

| English name | الاسم العربي |
|---|---|
| Shawarma House | بيت الشاورما (اسم بديل لا يُدمج إلا بعد التحقق من أنه نفس العلامة) |
| Shawarma Ayedh | شاورما عايض |
| Burgerizzr | برغرايززر |
| The Burgers Origin | ذا برجرز أوريجن |
| Century Burger | سنتشري برجر |
| Pickl | بيكل |
| Hardee's | هارديز |
| Domino's Pizza | دومينوز بيتزا |
| Pizza Hut | بيتزا هت |
| Maestro Pizza | مايسترو بيتزا |
| Papa Johns | بابا جونز |
| Five Guys | فايف قايز |
| Shake Shack | شيك شاك |
| Texas Chicken | تكساس تشيكن |
| Popeyes | بوبايز |
| Operation Falafel | أوبريشن فلافل |
| Zaatar w Zeit | زعتر وزيت |
| Najd Village | القرية النجدية |
| Aseeb | عسيب |
| Lusin | لوسين |
| Myazu | ميازو |
| CLAP | كلاب |
| COYA | كويا |
| P.F. Chang's | بي إف تشانغز |
| Chili's | تشيليز |
| Nando's | ناندوز |

Tier 3 — Recognized/local or category-important brands / الفئة الثالثة — شهرة عادية أو محلية معروفة

| English name | الاسم العربي |
|---|---|
| Shawaya Al Khaleej (if not already Tier 1 in the active registry) | شواية الخليج |
| Rosmar | روزمار |
| Fawwar Al Taif | فوار الطايف |
| Shawarma Classic | شاورما كلاسيك |
| Shawarma Time | شاورما تايم |
| Jafnah | جفنة |
| Maktoom Bakhlah | مكتوم بخلة |
| NOMAS | نوماس |
| Phet Phet | فيت فيت |
| Starbucks | ستاربكس |
| Dunkin' | دانكن |
| Barn's | بارنز |
| Tim Hortons | تيم هورتنز |
| Half Million | هاف مليون |
| Urth Caffé | أورث كافيه |
| Dose | دوز |
| Dr.Café | د. كيف |
| Subway | صب واي |
| Little Caesars | ليتل سيزرز |
| Pizza Inn | بيتزا إن |
| The Cheesecake Factory | ذا تشيزكيك فاكتوري |
| TGI Fridays | تي جي آي فرايديز |

## User-specified name requiring exact verification / اسم ذكره المستخدم ويتطلب تحققًا حرفيًا

- "بيدة شاورما" — "Bida Shawarma" (transliteration is provisional). Do not silently replace it with another brand or assume it means Bayt Al Shawarma. Search the authoritative brand aliases and active Riyadh places; if unresolved, keep it in a pending-verification list and ask for clarification only if necessary.

## Current source-index verification snapshot / حالة التحقق من فهرس العلامات الحالي

The checked source file `database/riyadh_brand_index.csv` in Hamed Smart Delivery currently contains these relevant restaurant brands: Kudu / كودو, McDonald's / ماكدونالدز, Bayt Al Shawarma / بيت الشاورما, Rosmar / روزمار, Fawwar Al Taif / فوار الطايف, Albaik / البيك, Herfy / هرفي, Shawarmer / شاورمر, Burger King / برجر كنج, Hardee's / هارديز, Domino's Pizza / دومينوز, and Pizza Hut / بيتزا هت.

تم فحص فهرس العلامات المصدر الحالي، ووجدت فيه الأسماء المذكورة أعلاه. هذا يثبت وجودها في **فهرس العلامات** فقط، ولا يثبت وحده أن لكل علامة فرعًا نشطًا مرتبطًا في قاعدة البيانات. كما أن بقية الأسماء في درجات الأهمية أعلاه مرشحة للإضافة والتحقق، وليست مؤكدة حاليًا في الفهرس.

The checked index does not currently list several requested/candidate brands, including Al Romansiah, Shawaya Al Khaleej, KFC, Al Tazaj, Mama Noura, Burgerizzr, Century Burger, Pickl, and the other candidates above. They must be added to the source brand registry with bilingual aliases, then linked only to verified active Riyadh branches. Do not report them as already present until the regenerated SQLite database confirms the brand records and branch links.

## Cluster ranking contract / عقد ترتيب التجمعات

1. Build the cluster's brand profile from **distinct verified active branches** linked to registered brands.
2. Give Tier 1 the strongest brand-importance weight, Tier 2 the next, and Tier 3 a meaningful but lower weight. Unclassified places do not gain brand-importance points.
3. Count both the number of distinct priority brands and the number of verified branches; cap duplicate inflation so one chain with many nearby duplicate records cannot overwhelm all other evidence.
4. A cluster containing one or more Tier 1/2/3 brands is eligible for the priority uplift. Multiple priority brands, or a mix of tiers, increase its importance.
5. Apply distance as a secondary penalty after brand importance and cluster quality. Example acceptance case: a 3 km cluster with two or more verified Tier 1/2/3 brands should outrank a 1 km cluster containing only unclassified ordinary restaurants, assuming both are valid and reachable.
6. Preserve existing routing, arrival, dwell timer, exclusions, order-received, delivery-completed, and next-cluster transition behavior. This registry changes hotspot ranking only.
7. Keep popularity tier and geographic density as separate fields/features. Do not infer live demand from brand fame or restaurant count.

## Verification and acceptance / التحقق ومعايير القبول

- Regenerate the authoritative Riyadh SQLite snapshot only after adding the bilingual brand registry and validated branch aliases.
- Verify SQLite integrity and report counts for each priority brand: brand row, active linked branches, unmatched aliases, and branches without valid coordinates.
- Verify all user-specified names, including Bayt Al Shawarma and the unresolved "بيدة شاورما", against the source index and resulting SQLite tables.
- Add tests for mixed-tier clusters, multiple priority brands, near ordinary vs farther priority cluster, duplicate branch protection, inactive branches, and missing/unverified brand links.
- Do not claim the live database or APK has been updated until the rebuilt SQLite snapshot is published, downloaded into the app build, and CI confirms the expected checks.


## Verified authoritative database integration — 2026-11-30

The priority directory has now been migrated into the existing authoritative Riyadh SQLite release without rebuilding or replacing its POI/hotspot data.

- Original data preserved: 54,766 active places, 7,778 active restaurants, and 488 restaurant hotspot clusters.
- Bilingual brand directory: 66 brands — Tier 1: 12, Tier 2: 26, Tier 3: 18.
- Exact source-backed brand-place links: 2,512 across 55 brands.
- Bayt Al Shawarma remains Tier 1 and has 3 source-backed Riyadh branch links.
- Shawarma House remains a separate brand identity.
- Ambiguous normalized alias candidates are skipped; conflicting multi-brand links are reconciled without inventing branches.
- SQLite integrity and foreign-key checks pass; the migration test verifies the original POI/hotspot counts remain unchanged.

The app build pipeline now requires the priority-tier columns and Bayt Al Shawarma branch link to be present in the embedded APK database.
