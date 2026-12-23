# CCN v6 — Korean (ko) glossary

Draft for reviewer approval. Plurals: Korean uses only the CLDR `other` category (`{n|other:주사위 #개}`).

**Speech level:** 합쇼체 (formal polite, `-ㅂ니다 / -십시오`) throughout: battle-log narration in the present tense (`이동합니다`, `후퇴합니다`), and instructions, prompts and card text as formal imperatives (`명령을 내리십시오`, `고르십시오`). This matches the register of Korean board-game rulebooks. Short UI labels, table cells and buttons are noun phrases (`이동 종료`, `방진 형성`).

**Particles after inserted values:** a `{n}` value can end in a vowel or a consonant (unit names, Leader names such as "Wellesley", side names, places), so templates use the standard localisation dual forms: `이(가)`, `을(를)`, `은(는)`, `와(과)`, `(으)로`. Where possible a particle-free structure is used instead (`'{1}' 카드를 냅니다`, `{2}에 있는 {1}`).

**Proper names** (Wellesley, Delaborde, Rolica) stay in Latin script, as they come from scenario data. The expansion title *Generals, Marshals & Tacticians* also stays in English.

| English | Korean | Note |
|---|---|---|
| Command card | 명령 카드 | counted with 장 (`명령 카드 6장`) |
| Tactic card | 전술 카드 | |
| Section card | 구역 카드 | |
| section | 구역 | the three board sections |
| Left Flank | 좌익 | also `flank.LEFT`; the card title order is section + action (`좌익 정찰`) |
| Center | 중앙 | |
| Right Flank | 우익 | |
| order (verb), issue an order | 명령을 내리다 / ~에 명령 | `부대 2개에 명령을 내리십시오` |
| ordered | 명령받은 / 명령받음 | |
| command (hand size value) | 지휘력 | kept distinct from the Leadership card (통솔) |
| unit | 부대 | counted with 개; every `unit.*` name ends in 부대 |
| block(s) | 블록 | counted with 개 |
| piece | 말 | game piece (unit or Leader) |
| Leader | 지휘관 | counted with 명; "French Leader" = 프랑스군 지휘관 |
| attached / detach | 배속 / 분리 | |
| Victory Banner(s) | 승리 깃발 | counted with 개; also used as the objective term |
| battle (verb/noun) | 전투(하다) | |
| ranged combat / fire | 원거리 사격 / 사격 | |
| melee | 근접전 | chosen over 백병전 (which suggests bayonets only) because cavalry melee is included |
| battle back | 응전 | **not** 반격, which is the Counter-attack card |
| retreat | 후퇴 | |
| hit | 명중 | |
| flag (die face) | 깃발 | same word as banner's 깃발 but always with 승리 for banners |
| sabre (die face) | 사브르 | loanword; 군도 is too general |
| Inf / Cav / Art (die faces) | 보병 / 기병 / 포병 | full two-syllable words are as short as the English abbreviations |
| Retire and Reform | 퇴각 재편 | 퇴각 (withdrawal) distinguishes it from a flag retreat (후퇴) |
| form square / in square | 방진 형성 / 방진 상태 | |
| out of square | 방진 해제 / 방진을 풀다 | |
| square track | 방진 트랙 | |
| First Strike | 선제공격 | card and response |
| Take Ground | 점령 전진 | advance into the vacated hex |
| Cavalry Breakthrough | 기병 돌파 | |
| Bonus Attack | 추가 공격 | |
| Combined Arms (Combat) | 제병 협동 (전투) | standard Korean military term |
| Grand Battery | 대포대 | Napoleonic *grande batterie* |
| Courier Rack | 전령 거치대 | EPIC: shared row of 5 face-up Command cards. |
| Leader casualty check | 지휘관 사상 판정 | |
| Leader escape | 지휘관 탈출 | caught = 포획 |
| baseline | 기준선 | the player's back row of hexes |
| hex | 헥스 | standard Korean wargame loanword |
| boundary hex | 경계 헥스 | |
| out of supply / Short Supply | 보급이 끊긴 / 보급 부족 | |
| Line Infantry | 전열보병 | |
| Light Infantry | 경보병 | |
| Grenadiers | 척탄병 | |
| Rifles | 라이플병 | 소총병 would be ambiguous (all infantry carried muskets) |
| Highland Infantry | 하일랜드 보병 | |
| Militia | 민병 | |
| Guard | 근위 (근위대) | Young Guard 청년근위대, Old Guard 고참근위대 |
| Foot Artillery | 도보 포병 | |
| Horse Artillery | 기마 포병 | |
| Light Cavalry | 경기병 | |
| Heavy Cavalry | 중기병 | |
| Cuirassiers | 흉갑기병 | |
| Lancers | 창기병 | |
| open ground / clear | 개활지 | |
| forest | 숲 | |
| hill | 언덕 | |
| rugged hill | 험준한 언덕 | |
| town | 마을 | |
| river / fordable river | 강 / 도섭 가능한 강 | |
| bridge | 다리 | |
| sand quarry | 모래 채석장 | |
| French / British / Portuguese (side) | 프랑스군 / 영국군 / 포르투갈군 | `army.*`; the `nation.*` adjective is 프랑스 / 영국 / 포르투갈 |
| Allies | 연합군 | |
| umpire override | 심판 개입 | short form 개입 |
| hot-seat | 핫시트 | |
| observer | 관전자 | |
| player aid | 플레이어 보조 자료 | |
| 2026 revision | 2026년판 | |

## Card titles

No Korean edition of CCN exists, so these are natural translations kept short for headings.

| English | Korean | Note |
|---|---|---|
| Scout (section) | 좌익/중앙/우익 정찰 | |
| Probe | 탐색 | |
| Attack | 공격 | |
| Assault | 강습 | |
| Coordinated Advance | 협동 전진 | |
| Flank Attack | 측면 공격 | |
| Forward | 전진 | |
| Recon in Force | 위력 정찰 | standard military term |
| Bayonet Charge | 총검 돌격 | |
| Bombard | 포격 | |
| Cavalry Charge | 기병 돌격 | |
| Counter-attack | 반격 | |
| Élan | 엘랑 | loanword, kept as a name |
| Fire and Hold | 사격 후 고수 | |
| First Strike | 선제공격 | |
| Force March | 강행군 | |
| Give Them the Cold Steel | 냉병기를 맛보여라 | exhortation, as in English |
| Leadership | 통솔 | |
| La Grande Manoeuvre | 라 그랑드 마뇌브르 | French title transliterated, as English keeps it in French |
| Rally | 재집결 | |
| Short Supply | 보급 부족 | |

## Settled in the December 2026 review
One word per game term, matching the card (Mark, 22 Dec 2026). These rows are in force across the module and the private card and scenario text; where a row above differs, this section wins.

| English | 한국어 | Note |
|---|---|---|
| Victory Banner | 승리 깃발 | Not 배너. |
| turn | 턴 | 차례 only in 차례로 and "선택할 차례". |
| melee | 근접전 |  |
| retreat | 후퇴 | 퇴각 only for Retire and Reform and the PF04 evacuation. |
| Corps Commander | 군단장 |  |
| battle notes | 전투 노트 |  |
| counter / marker | 마커 | Not 표지. |
| Give Them the Cold Steel | 냉병기를 맛보여라 |  |
| Take Command (card) | 지휘권 장악 |  |
| register | every sentence in 합니다 style, requests in 십시오; buttons stay short |  |
| Grand Battles; Generals, Marshals & Tacticians | (kept in English) | Product names: never translated. |
