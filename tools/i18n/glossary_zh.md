# CCN v6 — Simplified Chinese (zh) glossary

## Style decisions

- **Register:** concise rulebook imperative, with no 请 except in two system messages: 「命令左翼的1个部队或将领。」. Battle log uses neutral narration without 了 where possible: 「{0}撤退至{1}。」.
- **Punctuation:** full-width ，。：（）！？. `list.sep` = 「、」. Em dash — kept as in the source.
- **Plurals:** only `other`, with a measure word: 格 (hexes), 颗骰子, 次命中, 面旗, 个方块, 张命令卡.
- **Proper names** (Wellesley, Delaborde, Rolica) are kept in Latin script, to match the leader names the engine prints in the log and the map label.

## Glossary

| English | Chinese | Note |
|---|---|---|
| Command card | 命令卡 | |
| Section card | 区域卡 | |
| Tactic card | 战术卡 | |
| section | 区域 | |
| Left Flank / Center / Right Flank | 左翼／中央／右翼 | |
| order (verb) | 命令（下达命令） | Passive form: 受命. Status label: 已受命. |
| unit | 部队 | Counter: 个. Chosen over 单位 because it reads more naturally in narration. |
| block(s) | 方块 | |
| Leader | 将领 | Unnamed: 法军将领. |
| attached / detach / join | 附属／脱离／加入 | |
| Victory Banner | 胜利旗 | Counter: 面. As requested. The die face is the single character 旗. |
| command (hand size) | 指挥值 | |
| battle | 战斗 | |
| ranged combat | 远程射击 | |
| melee | 近战 | Chosen over 白刃战, which is used for the card Give Them the Cold Steel. |
| battle back | 反击 | Kept separate from the card Counter-attack (逆袭). |
| retreat | 撤退 | |
| Retire and Reform | 后撤重整 | |
| flag (die face) | 旗 | |
| sabre (die face) | 军刀 | |
| Inf / Cav / Art (die faces) | 步／骑／炮 | |
| form square / in square | 结成方阵／方阵中 | Leaving square: 解除方阵. |
| square track | 方阵记录条 | |
| First Strike | 先发制人 | |
| Take Ground | 夺取阵地 | |
| Cavalry Breakthrough | 骑兵突破 | |
| Bonus Attack | 追加攻击 | |
| Combined Arms (Combat) | 多兵种协同（战斗） | |
| Grand Battery | 大炮群 | |
| Courier Rack | 传令架 | EPIC: shared row of 5 face-up Command cards. |
| Leader casualty check | 将领伤亡检定 | |
| Leader escape | 突围 | Failure: 被俘. |
| eliminated | 被消灭 | |
| baseline | 底线 | |
| hex | 格（六角格） | 格 everywhere in the UI, for brevity. |
| boundary hex | 边界格 | |
| strategic move | 战略移动 | |
| out of supply | 断绝补给 | |
| Line Infantry | 战列步兵 | |
| Light Infantry | 轻步兵 | |
| Grenadiers | 掷弹兵 | |
| Rifles | 来复枪兵 | |
| Militia | 民兵 | 民兵步兵 in unit names. |
| Guard | 近卫 | Young Guard 青年近卫军, Old Guard 老近卫军 (established historical terms). |
| Highland Infantry | 高地步兵 | |
| Foot Artillery | 徒步炮兵 | |
| Horse Artillery | 骑炮兵 | |
| Light Cavalry | 轻骑兵 | |
| Heavy Cavalry | 重骑兵 | |
| Cuirassiers | 胸甲骑兵 | |
| Lancers | 枪骑兵 | |
| unit name pattern | 法军战列步兵部队 | Army + type + 部队. |
| French / British / Portuguese (army) | 法军／英军／葡军 | `nation.*`: 法国／英国／葡萄牙. |
| Allies | 盟军 | |
| open ground / Clear | 开阔地 | |
| forest | 森林 | |
| hill | 山丘 | |
| rugged hill | 崎岖山丘 | |
| town | 城镇 | |
| river | 河流 | |
| fordable river | 可涉渡河流 | |
| bridge | 桥梁 | |
| sand quarry | 采砂场 | |
| umpire override | 裁判裁定 | |
| hot-seat | 热座 | |
| observer | 观战者 | |
| scenario | 剧本 | Standard board-game term. |
| player aid | 玩家辅助卡 | |
| draw deck / discards | 抽牌堆／弃牌堆 | |

## Card titles

| English | Chinese | Card face |
|---|---|---|
| Scout Left Flank / Center / Right Flank | 左翼侦察／中央侦察／右翼侦察 | one line |
| Probe … | 左翼试探 … | one line |
| Attack … | 左翼进攻 … | one line |
| Assault … | 左翼强攻 … | one line |
| Coordinated Advance | 协同推进 | |
| Flank Attack | 侧翼攻击 | |
| Forward | 前进 | |
| Recon in Force | 武力侦察 | Established military term. |
| Bayonet Charge | 刺刀冲锋 | |
| Bombard | 炮击 | |
| Cavalry Charge | 骑兵冲锋 | |
| Counter-attack | 逆袭 | |
| Élan | 锐气 | |
| Fire and Hold | 坚守射击 | |
| First Strike | 先发制人 | |
| Force March | 强行军 | |
| Give Them the Cold Steel | 白刃战 | |
| Leadership | 统率 | |
| La Grande Manoeuvre | 大机动 | |
| Rally | 集结 | Kept separate from Retire and Reform (后撤重整). |
| Short Supply | 补给短缺 | |

## Settled in the December 2026 review
One word per game term, matching the card (Mark, 22 Dec 2026). These rows are in force across the module and the private card and scenario text; where a row above differs, this section wins.

| English | 中文 | Note |
|---|---|---|
| address | 你 | Not 您. |
| battle notes | 战役笔记 |  |
| Corps Commander | 军团长 |  |
| ignore (flags) | 忽略 |  |
| click | 点击 |  |
| Combined Arms | 多兵种协同 |  |
| retreat | 撤退 | 后撤 only for Retire and Reform and Fall Back. |
| Leader casualty check | 伤亡检定 |  |
| Élan | 锐气 |  |
| initiative die | 主动骰 |  |
| Take Command (card) | 接掌指挥 |  |
| Grand Battles; Generals, Marshals & Tacticians | (kept in English) | Product names: never translated. |
