# CCN v6 — Japanese (ja) glossary

## Style decisions

- **Register (Mark, 22 Dec 2026): polite sentences where the module speaks to the player, short labels on buttons.** Prompts, pop-ups, hints, tours and status messages use です／ます, and an instruction is 〜してください (「移動先のヘクスを選んでください。」). Buttons, menu items and headings stay short: a noun or the dictionary form (「方陣を組む」「完了」). Rule statements keep the plain rulebook voice used by Japanese wargame rules and card texts: card and rule texts, option descriptions, charts, and the short reasons why something is not allowed (「方陣を組めない」). Noun-ended fragments (「特別ルールなし。」) are fine in either.
- **Battle log: plain past tense** (〜した): 「{0}は{1}へ退却した。」. Static rule statements (notes, card texts) stay in the present: 〜する／〜できない.
- **Punctuation:** full-width 、。：（）！？. `list.sep` = 「、」. Em dash — kept as in the source. Card titles in log text are put in 「」.
- **Plurals:** only `other`. A counter word goes after the number (`{1|other:#ヘクス}`, `ダイス{2|other:#個}`, `{6|other:#命中}`, `{7|other:旗#}`).
- **Proper names** (Wellesley, Delaborde, Rolica) are kept in Latin script because the engine prints leader names in Latin script in the log, and the map label is "Rolica".

## Glossary

| English | Japanese | Note |
|---|---|---|
| Command card | 命令カード | The "order" verb is 命令を出す, so the card name matches it. |
| Section card | セクションカード | Matches 「セクション」 below. |
| Tactic card | 戦術カード | |
| section | セクション | Katakana is used because "区域" reads like a map region. |
| Left Flank / Center / Right Flank | 左翼／中央／右翼 | Short forms; also used for `flank.*`. |
| order (verb) | 命令を出す | Passive form: 命令を受ける／命令が出る. Status label: 命令済み. |
| unit | ユニット | Counter: ユニット1つ, or 「#ユニット」. |
| block(s) | ブロック | |
| Leader | 指揮官 | Unnamed Leader: フランス軍指揮官. |
| attached / detach | 付属／離脱 | Joining a unit: 合流. |
| Victory Banner | 勝利バナー | Chosen over 勝利旗 because the die face "flag" is 旗, and 旗 appears in every combat line. Counter: つ. |
| command (hand size) | 指揮値 | Used for Assault, Élan and Rally, and for the "COMMAND n" panel label. |
| battle (verb/noun) | 戦闘（する） | |
| ranged combat / fire | 射撃 | Standard term; 遠距離 is not needed. |
| melee | 白兵戦 | The classic term for bayonet and sabre combat; 近接戦闘 sounds modern or tactical. |
| battle back | 反撃 | Kept separate from the card Counter-attack (逆襲). |
| retreat | 退却 | |
| Retire and Reform | 後退再編 | |
| flag (die face) | 旗 | |
| sabre (die face) | サーベル | |
| Inf / Cav / Art (die faces) | 歩／騎／砲 | One kanji each, for narrow labels. |
| form square / in square | 方陣を組む／方陣（を組んでいる） | Leaving square: 方陣を解く. |
| square track | 方陣トラック | |
| First Strike | 先制攻撃 | Both the card and the response. |
| Take Ground | 地歩獲得 | |
| Cavalry Breakthrough | 騎兵突破 | |
| Bonus Attack | ボーナス攻撃 | |
| Combined Arms (Combat) | 諸兵科連合（攻撃） | Standard military term. |
| Grand Battery | 大砲列 | Grande batterie. The original title is kept in brackets for the expansion name. |
| Courier Rack | 伝令ラック | EPIC: shared row of 5 face-up Command cards; loanword ラック as in 方陣トラック. |
| Leader casualty check | 指揮官損害判定 | |
| Leader escape | 指揮官の脱出 | 「{1}を突破して脱出」. Failure: 捕捉. |
| eliminated | 除去 | |
| baseline | ベースライン | |
| hex | ヘクス | |
| boundary hex | 境界ヘクス | |
| strategic move | 戦略移動 | |
| out of supply | 補給切れ | |
| Line Infantry | 戦列歩兵 | |
| Light Infantry | 軽歩兵 | |
| Grenadiers | 擲弾兵 | |
| Rifles | ライフル兵 | |
| Militia | 民兵 | 民兵歩兵 in unit names. |
| Guard | 近衛 | Young Guard 青年近衛, Old Guard 古参近衛. |
| Highland Infantry | ハイランド歩兵 | |
| Foot Artillery | 徒歩砲兵 | |
| Horse Artillery | 騎馬砲兵 | |
| Light Cavalry | 軽騎兵 | |
| Heavy Cavalry | 重騎兵 | |
| Cuirassiers | 胸甲騎兵 | |
| Lancers | 槍騎兵 | |
| unit name pattern | フランス戦列歩兵ユニット | Nation + type + ユニット. Grenadiers, Rifles, Lancers and Cuirassiers also get ユニット, for consistency. |
| French / British / Portuguese (army) | フランス軍／イギリス軍／ポルトガル軍 | `army.*`, side names. `nation.*` drops 軍. |
| Allies | 連合軍 | |
| open ground / Clear | 平地 | |
| forest | 森 | |
| hill | 丘 | |
| rugged hill | 険しい丘 | |
| town | 町 | |
| river | 川 | |
| fordable river | 渡渉可能な川 | |
| bridge | 橋 | |
| sand quarry | 採砂場 | |
| umpire override | 審判裁定 | |
| hot-seat | ホットシート | |
| observer | 観戦者 | |
| player aid | プレイヤーエイド | |
| draw deck / discards | 山札／捨て札 | |

## Card titles

| English | Japanese | Card face |
|---|---|---|
| Scout Left Flank / Center / Right Flank | 左翼斥候／中央斥候／右翼斥候 | 左翼\n斥候 |
| Probe … | 左翼偵察攻撃 … | 左翼\n偵察攻撃 |
| Attack … | 左翼攻撃 … | 左翼\n攻撃 |
| Assault … | 左翼強襲 … | 左翼\n強襲 |
| Coordinated Advance | 協同前進 | one line |
| Flank Attack | 両翼攻撃 | one line. The card orders units on both flanks. |
| Forward | 前進 | |
| Recon in Force | 威力偵察 | Established military term. |
| Bayonet Charge | 銃剣突撃 | |
| Bombard | 砲撃 | |
| Cavalry Charge | 騎兵突撃 | |
| Counter-attack | 逆襲 | |
| Élan | エラン | A loanword. 士気高揚 sounds like a morale rule. |
| Fire and Hold | 停止射撃 | |
| First Strike | 先制攻撃 | |
| Force March | 強行軍 | |
| Give Them the Cold Steel | 白刃を見舞え | Keeps the exhortation. Card face: 白刃を\n見舞え. |
| Leadership | 統率 | |
| La Grande Manoeuvre | 大機動 | |
| Rally | 再集結 | |
| Short Supply | 補給不足 | The unit's state is 補給切れ. |

## Settled in the December 2026 review
One word per game term, matching the card (Mark, 22 Dec 2026). These rows are in force across the module and the private card and scenario text; where a row above differs, this section wins.

| English | 日本語 | Note |
|---|---|---|
| Victory Banner | 勝利バナー | Counter つ. |
| baseline | ベースライン |  |
| hit | 命中 | Not ヒット. |
| Iconic Commander | 象徴的指揮官 |  |
| Corps Commander | 軍団長 |  |
| battle notes | 戦闘ノート |  |
| Default Action | デフォルトアクション |  |
| Tactic card (EPIC) | タクティックカード | Apart from 戦術家カード (Tactician card). |
| Mother Russia roll | 母なるロシア判定 |  |
| Leader casualty check | 指揮官損害判定 |  |
| Give Them the Cold Steel | 白刃を見舞え |  |
| Take Command (card) | 指揮掌握 |  |
| register | player-addressed text polite (〜してください); buttons short; log lines, rule and option texts and refusal reasons plain |  |
| Grand Battles; Generals, Marshals & Tacticians | (kept in English) | Product names: never translated. |
