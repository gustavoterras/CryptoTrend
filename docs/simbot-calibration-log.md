# SimBot — Histórico de Relatórios e Calibração

> **Regra obrigatória:** antes de analisar qualquer novo relatório JSON do bot, **leia este arquivo inteiro** para comparar os KPIs, validar o impacto das mudanças aplicadas e registrar o novo relatório ao final deste documento.
>
> **Glossário de termos técnicos:** consulte [`docs/simbot-glossary.md`](./simbot-glossary.md) para explicações em linguagem simples dos regimes, métricas e alertas citados abaixo.

---

## Tabela Comparativa entre Relatórios

| # | Período (UTC) | Perfil | Moedas | Candles | Trades Fechados | Win Rate | Net PnL (USD) | Retorno % | Profit Factor | Expectancy | Max DD % | Avg MFE | Avg MAE | Ordens Instant (<1s) | Ordens Atrasadas (>=1s) | `hadAppPause` |
|---|---|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|---|---|
| **#1** | 2026-12-20 15:30 → 2026-12-21 11:05 | `ADVANCED` | BTC, ETH, SOL | Parte `1D+5m` (pré-fix) / `15m` | 21 | 33,33% | -$24,05 | -2,41% | 0,30 | -$1,15 | 2,84% | +0,53% | -0,51% | 14 (50% WR, -$1,92) | 7 (0% WR, -$22,14) | 0 / 32 (false) |
| **#2 (Acum.)** | 2026-12-20 15:30 → 2026-12-21 22:02 | `ADVANCED` | BTC, ETH, SOL, HYPE | Acum. (#1–#32 pré-M1..M4 + #34–#226 `15m` pós-M1..M4) | 29 | 34,48% | -$30,10 | -3,01% | 0,36 | -$1,04 | 4,07% | +0,54% | -0,50% | 20 (50% WR, -$2,74) | 9 (0% WR, -$27,36) | 0 / 226 (false) |
| **#2 (Limpo pós-M1..M4)** | 2026-12-21 15:04 → 2026-12-21 22:02 | `ADVANCED` | BTC, SOL, HYPE | `15m` puro (`M0`–`M4` ativos) | 6 | **50,00%** | **-$0,82** | -0,08% | **0,89** | -$0,14 | — | **+0,70%** | **-0,27%** | 6 (50% WR, -$0,82) | 0 (—) | 0 / 193 (false) |
| **#3 (Limpo pós-M5..M8)** | 2026-12-22 00:24 → 2026-12-22 10:49 | `ADVANCED` | BTC, ETH, NEAR, SOL | `15m` + `1h` HTF (`M0`–`M8` ativos) | **1** *(5,6% fill rate)* | 0,00% *(n=1)* | -$6,77 | -0,68% | 0,00 *(n=1)* | -$6,77 | 0,68% | +0,50% | -1,16% | **0** | 1 (0% WR, -$6,77, 55s) | 0 / 18 (false) |
| **#4 (Limpo pós-M9..M11)** | 2026-12-22 12:36 → 2026-12-23 10:15 | `ADVANCED` | BTC, ETH, HYPE, NEAR, SOL | `15m` + `1h` HTF (`M0`–`M11` + fricção realista) | **9** *(21,2% fill incl. 2 abertos)* | 11,11% *(1W / 8L)* | -$15,86 | -1,59% | 0,49 | -$1,76 | 2,60% | **+0,78%** | -1,37% | 6 (16,7% WR, -$9,76) | 3 (0% WR, -$6,09) | 0 / 52 (false) |
| **#5 (Limpo pós-M12..M14/P2)** | 2026-12-24 04:33 → 2026-12-25 13:02 | `ADVANCED` | BTC, ETH, HYPE, NEAR, SOL | `15m` + `1h` HTF (`M0`–`M14`, `S0`–`P2`) | **6** *(9,0% fill; 10,4% incl. 1 aberto)* | **83,33%** *(5W / 1L)* | **+$6,38** | **+0,64%** | **3,28** | **+$1,06** | **0,28%** | **+1,70%** | **-0,41%** | 2 (100% WR, +$1,00) | 4 (75% WR, +$5,38) | 0 / 67 (false) |
| **#6 (Binance Live pós-P14/P15)** | 2026-12-25 14:27 → 2026-12-28 04:18 | `ADVANCED` (`LONG`-only, $100 cap) | BTC, ETH, HYPE, NEAR, SOL | `15m` + `1h` HTF (`M0`–`M14`, `S0`–`P2`, `P14`, `P15`) | **5** *(7,7% fill)* | **60,00%** *(3W / 2L)* | **-$0,05** | **-0,05%** | **0,88** | **-$0,01** | **0,28%** *(3015m)* | +0,47% | -0,62% | 1 (0% WR, -$0,25) | 4 (75% WR, +$0,20) | 0 / 65 (false) |
| **#7 (Binance Live acum. pós-M15/P19a)** | 2026-12-25 14:27 → 2026-12-30 23:53 | `ADVANCED` (`LONG`-only, $100 cap) | BTC, ETH, HYPE, NEAR, SOL | `15m` + `1h` HTF (`M0`–`M15`, `S0`–`P2`, `P14`, `P15`, `P19a`) | **13** *(7,3% fechados; +2 ativos)* | **53,85%** *(7W / 6L; 63,6% s/ #209/#238)* | **-$0,14** *(+$0,03 s/ #209/#238)* | **-0,14%** | **0,86** *(1,04 s/ #209/#238)* | **-$0,01** | **0,77%** *(7207m)* | **+0,73%** | -0,67% | 2 (50% WR, -$0,25) | 11 (54,55% WR, +$0,11) | 0 / 178 (false) |

---

## Relatório #1 — Baseline 24h Live Run (2026-12-20 → 2026-12-21)

### Metadados da Execução
- **Janela observada:** `2026-12-20T15:30:54Z` → `2026-12-21T11:05:18Z` (~19h35 contínuas com ordens abertas)
- **Perfil:** `ADVANCED` (`minScore = 20`, `minRiskReward = 1.3`, `allowConditionalStatus = true`, `cooldownMillis = 3m`, `expirationMillis = 60m`, `riskPerTradePct = 2%`)
- **Moedas monitoradas:** `BTC`, `ETH`, `SOL`
- **Estabilidade em background:** `hadAppPause = false` em **32/32** registros (Foreground Service funcionando sem interrupções)
- **Total de registros no JSON:** 32 (21 `CLOSED`, 2 `EXECUTED` em aberto `#30 SOL` / `#32 BTC`, 7 `CANCELLED/REPLACED`, 2 `EXPIRED`)
- **Observação de contexto técnico:** parte inicial desta janela rodou antes/durante a correção do bug que misturava candles históricos `1D` (31 dias) com velas ao vivo de `5m` no `MarketStreamHub` (corrigido posteriormente para `15m` puro).

### KPIs Principais
| Métrica | Valor |
|---|---:|
| Trades fechados | 21 (7 vitórias / 14 derrotas) |
| Win Rate | 33,33% |
| Net PnL | -$24,05 |
| Lucro bruto / Prejuízo bruto | +$10,27 / -$34,33 |
| Ganho médio / Perda média | +$1,47 / -$2,45 |
| **Payoff / R:R realizado** | **0,60** *(configurado: >= 1,30)* |
| Profit Factor | 0,30 |
| Expectancy por trade | -$1,15 |
| Max Drawdown | 2,84% |
| Retorno total | -2,41% |
| Avg MFE / Avg MAE | +0,53% / -0,51% |

### Quebras Analíticas

#### 1. Tempo até execução (`executedAt - openedAt`)
| Tipo de preenchimento | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| Instantânea (`< 1s`) | 14 | 7 | 50,0% | -$1,92 |
| Atrasada / Pullback (`>= 1s`) | 7 | 0 | **0,0%** | **-$22,14** |

#### 2. Score de entrada (`|score|`)
| Faixa | Trades | Net PnL | % do prejuízo líquido |
|---|---:|---:|---:|
| `|score| == 20` (no piso exato) | 15 (71%) | **-$20,60** | 85,7% |
| `|score| > 20` | 6 (29%) | -$3,46 | 14,3% |

#### 3. Por moeda
| Moeda | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| BTC | 5 | 2 | 40,0% | -$6,25 |
| ETH | 6 | 1 | 16,7% | -$8,58 |
| SOL | 10 | 4 | 40,0% | -$9,23 |

#### 4. Por direção
| Direção | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| LONG | 17 | 6 | 35,3% | **-$25,23** |
| SHORT | 4 | 1 | 25,0% | **+$1,17** |

#### 5. Por motivo de fechamento
| Motivo | Trades | Net PnL |
|---|---:|---:|
| `SL_FULL` | 13 | -$34,05 |
| `DEFENSIVE_BE` | 1 | -$0,28 |
| `TP1_BE` | 1 | +$0,20 |
| `TP1_TRAILING` | 2 | +$3,36 |
| `TP2` | 4 | +$6,71 |

### Anomalias Específicas Registradas
1. **Devolução de trades com lucro elevado (`MFE >= 0,90%` que fecharam negativos = -$9,36):**
   - `#8` ETH (`LONG`): MFE **+0,90%** → MAE -1,12% → **`-$5,91`** (`SL_FULL`)
   - `#17` BTC (`LONG`): MFE **+1,26%** → MAE -1,08% → **`-$3,17`** (`SL_FULL`)
   - `#25` ETH (`LONG`): MFE **+1,21%** → MAE -0,89% → **`-$0,28`** (`DEFENSIVE_BE`, negativo por taxa)
2. **Rajada de stops em SOL em 8 minutos (`22:31`–`22:39 UTC` = -$7,82 / 32,5% do prejuízo):**
   - `#16`: aberta `22:31:57`, stop em **40s**, MAE -0,54%, `-$2,89`
   - `#18`: aberta `22:36:01` (3m24s após stop), stop em **11s**, MAE -0,24%, `-$2,17`
   - `#19`: aberta `22:39:12` (3m00s após stop), stop em **8m07s**, MAE -0,36%, `-$2,76`
3. **Alvos curtos encerrados com pouco deslocamento vs stops longos:**
   - `#20` SOL `TP2`: MFE +0,37%, `+$0,53`
   - `#24` SOL `TP2`: MFE +0,53%, `+$0,88`
   - `#15` ETH `SHORT` (melhor trade): MFE +1,50%, `+$3,82` (`TP2`)
4. **Rotatividade de ordens armadas:** 7 `REPLACED` + 2 `EXPIRED` em 32 registros.
5. **Trades abertos no momento do snapshot:** `#30` SOL (`LONG`, score 20, -$0,18, MAE -0,84%) e `#32` BTC (`LONG`, score 21, -$0,21, MAE -0,79%).

### Problemas Diagnosticados (Baseline #1)
- **P1 — Execução atrasada sem revalidação do sinal:** ordens pendentes (`ARMED`) são preenchidas até 57 min depois, quando o fluxo/confluência já virou contra (`0% WR`, `-$22,14`, 92% do prejuízo).
- **P2 — Payoff invertido (R:R real 0,60):** ganhos médios (+$1,47) são muito menores que perdas médias (-$2,45), e o `DEFENSIVE_BE` / trailing não protege trades que atingem `+0,90%–1,26%` de lucro.
- **P3 — Piso de score muito baixo (`minScore = 20`) + `allowConditionalStatus = true`:** 71% das entradas ocorreram exatamente no piso `|score| == 20`, concentrando 85,7% do prejuízo (`-$20,60`).
- **P4 — Cooldown pós-stop curto demais (`3m`) + stops micro:** permite rajadas de *whipsaw* na mesma moeda e stops entre `-0,24%` e `-0,42%` que são consumidos por ruído/taxas (`0,20%` ida e volta).
- **P5 — Contaminacão histórica `1D + 5m` no início da janela:** parte do período rodou antes da correção para `15m` puro no `MarketStreamHub`.

### Backlog de Melhorias Sugeridas (Status)
- [x] **M0 — Corrigir timeframe do motor para `15m` puro e isolar do gráfico de detalhes** *(aplicado em 2026-12-20 em `CoinbaseHistoricalCandlesService` e `MarketStreamHub` — ainda precisa de rodada limpa de 24h para medir o efeito isolado!)*
- [x] **M1 — Revalidar score/confluência no momento do fill de ordens `ARMED` + reduzir expiração (`60m` → `20m`)** *(aplicado em 2026-12-21 em `SimBotEngine` e `SimBotModels`: fills atrasados `>= 1s` cancelam com `SIGNAL_INVALIDATED` se direção virar, `|score| < minScore`, houver conflito ou alerta bloqueado; expiração `ADVANCED` = `20m`)*
- [x] **M2 — Elevar `minScore` do `ADVANCED` (`20` → `30`) e desativar `allowConditionalStatus` (`true` → `false`)** *(aplicado em 2026-12-21 em `SimBotModels`)*
- [x] **M3 — Aumentar cooldown pós-stop na mesma moeda (`3m` → `15m` após `SL_FULL`) + piso mínimo de distância de stop (`>= 0,60%`)** *(aplicado em 2026-12-21 em `SimBotModels`, `SimBotDao`, `SimBotRepository`, `SimBotSessionManager` e `SimBotEngine`)*
- [x] **M4 — Ajustar proteção/break-even positivo (`3× feeRate = 0,30%`) e profit-lock/trailing automático a partir de `+0,80%` de MFE (trailing em `+1,15%`)** *(aplicado em 2026-12-21 em `SimBotEngine` e `SimBotModels`)*

---

## Relatório #2 — Sessão Acumulada com Virada para `M0`–`M4` (2026-12-20 → 2026-12-21)

### Metadados da Execução
- **Janela observada:** `2026-12-20T15:30:54Z` → `2026-12-21T22:02:52Z` (~30h32 acumuladas na mesma conta sem reset)
- **Itens do backlog ativos:**
  - `#1`–`#33` (pré-`M1`–`M4`, incluindo os 21 trades do Relatório #1 + `#30` SOL e `#32` BTC que estavam abertos no snapshot anterior e fecharam em `SL_FULL` com `-$5,22`)
  - **`#34`–`#226` (pós-`M0` + `M1` + `M2` + `M3` + `M4`, a partir de `2026-12-21T15:04:52Z`)**
- **Perfil:** `ADVANCED` (`minScore = 30`, `minRiskReward = 1.3`, `allowConditionalStatus = false`, `cooldownMillis = 3m` / `stopLossCooldownMillis = 15m`, `expirationMillis = 20m`, `minStopDistancePct = 0.60%`)
- **Moedas monitoradas:** `BTC`, `ETH`, `SOL`, `HYPE`
- **Estabilidade em background:** `hadAppPause = false` em **226/226** registros (100% estável)
- **Total de registros no JSON:** 226 (29 `CLOSED`, 1 `EXECUTED` em aberto `#226 BTC SHORT` score `-31`, `-$0,48`; 5 `EXPIRED`; 8 `REPLACED`; **183 `SIGNAL_INVALIDATED`** concentrados em `HYPE` `#37`–`#219`)

### Delta vs Relatório #1 (Acumulado e Recorte Limpo pós-`M1`–`M4`)
| Métrica | Relatório #1 (pré-M1..M4) | Relatório #2 Acumulado (`#1..#225`) | **Relatório #2 Limpo (`#34..#225`, M0–M4)** | Delta Limpo vs #1 |
|---|---:|---:|---:|---:|
| Trades fechados | 21 | 29 | **6** (3W / 3L) | — |
| Win Rate | 33,33% | 34,48% | **50,00%** | **+16,67 pp** |
| Net PnL | -$24,05 | -$30,10 | **-$0,82** | +$23,23 |
| Lucro bruto / Prejuízo bruto | +$10,27 / -$34,33 | +$16,60 / -$46,70 | **+$6,33 / -$7,15** | — |
| Ganho médio / Perda média | +$1,47 / -$2,45 | +$1,66 / -$2,46 | **+$2,11 / -$2,38** | +$0,64 / +$0,07 |
| **Payoff / R:R realizado** | **0,60** | 0,68 | **0,89** | **+0,29** |
| Profit Factor | 0,30 | 0,36 | **0,89** | **+0,59** |
| Expectancy por trade | -$1,15 | -$1,04 | **-$0,14** | **+$1,01** |
| Avg MFE / Avg MAE | +0,53% / -0,51% | +0,54% / -0,50% | **+0,70% / -0,27%** | **+0,17 pp / +0,24 pp** |
| Devoluções `MFE >= 0,90%` | 3 (-$9,36) | 3 (-$9,36, todas antigas) | **0** | **-3 (eliminadas)** |
| Rajadas pós-stop na mesma moeda | 1 (3 stops em 8 min) | 1 (antiga) | **0** | **-1 (eliminada)** |

### Quebras Analíticas (Recorte Limpo pós-`M1`–`M4`: `#34`–`#225`, n=6)

#### 1. Tempo até execução (`executedAt - openedAt`)
| Tipo de preenchimento | Acumulado (n=29) | Limpo pós-`M1`–`M4` (n=6) |
|---|---|---|
| Instantânea (`< 1s`) | 20 trades, 50,0% WR, -$2,74 | **6 trades, 50,0% WR, -$0,82** |
| Atrasada (`>= 1s`) | 9 trades, 0,0% WR, -$27,36 *(todas pré-M1)* | **0 trades** |

#### 2. Score de entrada (`|score|`)
| Faixa (pós-`M2`) | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| `|score| == 30` (novo piso) | 5 | 3 | 60,0% | +$2,57 |
| `|score| > 30` (`#36 BTC`, score 36) | 1 | 0 | 0,0% | -$3,39 |

#### 3. Por moeda (Limpo pós-`M1`–`M4` vs Acumulado)
| Moeda | Limpo (n=6) | Acumulado (n=29) |
|---|---|---|
| BTC | 3 trades, 1W (33,3%), -$4,45 | 9 trades, 3W (33,3%), -$13,51 |
| ETH | 0 trades | 6 trades, 1W (16,7%), -$8,58 |
| HYPE | 2 trades, 1W (50,0%), **+$2,42** | 2 trades, 1W (50,0%), **+$2,42** |
| SOL | 1 trade, 1W (100,0%), **+$1,21** | 12 trades, 5W (41,7%), -$10,43 |

#### 4. Por direção
| Direção | Limpo pós-`M1`–`M4` (n=6) | Acumulado (n=29) |
|---|---|---|
| LONG | 4 trades, 1W (25,0%), **-$3,29** | 23 trades, 7W (30,4%), **-$33,74** |
| SHORT | 2 trades, 2W (**100,0%**), **+$2,47** | 6 trades, 3W (**50,0%**), **+$3,64** |

#### 5. Por motivo de fechamento (Limpo pós-`M1`–`M4`)
| Motivo | Trades | Net PnL | Detalhes |
|---|---:|---:|---|
| `SL_FULL` | 3 | -$7,15 | `#34 BTC` (-$2,32, MAE **-0,28%**), `#36 BTC` (-$3,39, MAE **-0,50%**), `#220 HYPE` (-$1,44, MAE **-0,39%**) |
| `TP1_BE` | 1 | +$1,26 | `#223 BTC SHORT` (MFE +1,08%, MAE -0,07%) |
| `TP1_TRAILING` | 1 | +$1,21 | `#224 SOL SHORT` (MFE +1,08%, MAE -0,23%) |
| `TP2` | 1 | +$3,86 | `#225 HYPE LONG` (MFE +1,20%, MAE -0,14%) |

### Novos Problemas / Bugs Diagnosticados (Relatório #2)
- **P6 — Loop crítico de `SIGNAL_INVALIDATED` em `HYPE` (`#37`–`#219` = 183 cancelamentos em 73s):** entre `17:03:46Z` e `17:04:59Z`, o motor armou e cancelou a mesma ordem `HYPE LONG` a cada 20ms–500ms. Causa raiz em `SimBotEngine`: `evaluateSetupWithReason` arma a ordem sem validar se o preço atual já violou o `stopLossPrice` (nem se `calculatePositionSizing` consegue dimensionar a posição), e `evaluateArmedTick` cancela imediatamente sem cooldown (e também rejeita `signal.hasConflict` no fill atrasado mesmo no perfil `ADVANCED`, que permite `hasConflict` ao armar).
- **P7 — `minStopDistancePct` (`0,60%`) furado no preço real de fill:** todos os **3 stops pós-`M1`–`M4`** fecharam com MAE abaixo de `0,60%` (`-0,28%`, `-0,50%`, `-0,39%`). Causa raiz em `SimBotEngine.isSetupGeometryValid`: a regra mede `|entryTriggerPrice - stopLossPrice|`, mas quando o preço spot já está dentro da zona/abaixo do trigger no momento do fill instantâneo, a distância real `|fillPrice - stopLossPrice|` encolhe para `0,28%`–`0,50%`, tomando stop em ruído normal de `15m`.
- **P8 — Assimetria direcional (`LONG` contra-tendência):** tanto no acumulado (`LONG` 30,4% WR / `-$33,74` vs `SHORT` 50,0% WR / `+$3,64`) quanto no pós-`M1`–`M4` (`LONG` 25% WR / `-$3,29` vs `SHORT` 100% WR / `+$2,47`), o motor continua comprando repiques curtos no `15m` sem confirmar a tendência maior (`1h`).

### Novos Itens de Backlog (Pós-Relatório #2)
- [x] **M5 — Validar distância mínima de stop (`>= 0,60%`) em relação ao `currentPriceUsd`/`fillPrice` real** *(aplicado em 2026-12-21 em `SimBotEngine`: `isSetupGeometryValid` valida distância real contra `currentPriceUsd` em fills imediatos e rejeita stop já violado; `evaluateArmedTick` cancela com `SIGNAL_INVALIDATED` se o fill real deixar `< 0,60%` de stop)*
- [x] **M6 — Corrigir loop `SIGNAL_INVALIDATED`:** *(aplicado em 2026-12-21 em `SimBotEngine` e `SimBotSessionManager`: `armTrade` valida geometria e dimensionamento contra o spot real em fill imediato, fill atrasado do `ADVANCED` alinha regra de `hasConflict` para entradas a favor da tendência, e `SimBotSessionManager` aplica cooldown de `60s` por moeda após `SIGNAL_INVALIDATED`)*
- [x] **M7 — Adicionar filtro de macrotendência `1h` derivado dos 240 candles de `15m` do `MarketStreamHub`** *(aplicado em 2026-12-21 em `TradingConfluenceSetupModels`, `TradingConfluenceSetupBuilder`, `TradingConfluenceCalculator`, `SimBotModels`, `SimBotMarketCoordinator` e `SimBotEngine`: reamostragem local `15m → 1h` com `EMA(9)/EMA(21)` sem chamadas extras de rede, headwind de `25%` contra a tendência `1h` na confluência, bloqueio contra-tendência no `CONSERVATIVE` e exigência de `minScore + 15` (`45`) sem conflito no `MODERATE`/`ADVANCED`)*
- [x] **M8 — Calibração de Payoff e R:R líquido pós-taxas (`0,20%` ida e volta):** *(aplicado em 2026-12-21 em `TradingConfluenceSetupBuilder`, `SimBotModels` e `SimBotEngine`: validação obrigatória de `R:R líquido` descontando taxas (`1,25` Conservador / `1,15` Moderado / `1,10` Avançado) tanto ao armar quanto no fill; piso mínimo de stop elevado de `0,60%` → `0,80%`; parcial de `TP1` elevada para `65%/35%` no Avançado/Conservador e `60%/40%` no Moderado; fills favoráveis preservam `TP1`/`TP2` estruturais sem encurtar alvos)*

---

## Relatório #3 — Primeira Rodada Limpa Pós-`M5`–`M8` (2026-12-22)

### Metadados da Execução
- **Janela observada:** `2026-12-22T00:24:59Z` → `2026-12-22T10:49:59Z` (~10h25 contínuas em conta limpa pós-reset, IDs `#1`–`#18`)
- **Itens do backlog ativos:** **`M0` + `M1` + `M2` + `M3` + `M4` + `M5` + `M6` + `M7` + `M8`**
- **Perfil:** `ADVANCED` (`minScore = 30`, `minRiskReward = 1.3`, `minNetRiskReward = 1.10`, `minStopDistancePct = 0.80%`, `allowConditionalStatus = false`, `expirationMillis = 20m`, `stopLossCooldownMillis = 15m`, `SIGNAL_INVALIDATED` cooldown `60s`, filtro HTF `1h` ativo com `+15` pts contra-tendência)
- **Moedas observadas nos registros:** `BTC` (9), `ETH` (5), `NEAR` (3), `SOL` (1)
- **Estabilidade em background:** `hadAppPause = false` em **18/18** registros (100% estável)
- **Total de registros no JSON:** **18** — apenas **1 `CLOSED`** (**5,6%** de conversão), **9 `EXPIRED`** (50,0%, todas em exatos `20m00s`), **5 `SIGNAL_INVALIDATED`** (27,8%, duração `2m45s`–`19m23s`), **3 `REPLACED`** (16,7%, duração `2m57s`–`4m00s`), **0 em aberto**

### Delta vs Relatórios Anteriores
| Métrica | #1 Baseline (n=21) | #2 Limpo M0–M4 (n=6) | **#3 Limpo M0–M8 (n=1)** | Leitura |
|---|---:|---:|---:|---|
| Trades fechados | 21 | 6 | **1** *(amostra insuficiente)* | Taxa de fill despencou para **5,6%** (`1/18`) |
| Win Rate | 33,33% | 50,00% | 0,00% *(0W / 1L)* | Sem significância estatística com `n = 1` |
| Net PnL | -$24,05 | -$0,82 | -$6,77 (-0,68%) | Sizing correto (`~50%` exposição × `1,16%` SL + `0,20%` taxas) |
| Payoff / R:R realizado | 0,60 | 0,89 | — *(0 vitórias)* | Não mensurável com `n = 1` |
| Avg MFE / Avg MAE | +0,53% / -0,51% | +0,70% / -0,27% | +0,50% / **-1,16%** | **M5/M8 confirmados:** zero micro-stops `< 0,80%` |
| Fills instantâneos (`< 1s`) | 14 (67%) | **6 (100%)** | **0 (0%)** | **Sinal de alerta (`P9`):** fills imediatos sumiram |
| Fills atrasados (`>= 1s`) | 7 (0% WR) | 0 | **1** (`#4 SOL`, delay `55,2s`) | Único fill ocorreu em pullback rápido |
| Loop `SIGNAL_INVALIDATED` | 0 | **183 em 73s** | **0** *(5 normais em 10h25)* | **M6 confirmado:** loop 100% eliminado |
| Devoluções `MFE >= 0,90%` | 3 (-$9,36) | 0 | **0** | Proteção intacta |
| Rajadas pós-stop | 1 (3 em 8m) | 0 | **0** | Cooldown intacto |

### Quebras Analíticas (Relatório #3)

#### 1. Funil de Execução das 18 Ordens Armadas
| Status / Motivo | Quantidade | % | Moedas / Detalhes |
|---|---:|---:|---|
| `CLOSED` (`SL_FULL`) | **1** | 5,6% | `#4 SOL LONG` (score `+30`, delay `55,2s`, duração `2h48m`, MFE `+0,50%`, MAE `-1,16%`, `-$6,77`) |
| `EXPIRED` (`20m00s`) | **9** | **50,0%** | `BTC` (`#13,#14,#15,#18`), `ETH` (`#6,#7,#8`), `NEAR` (`#5,#11`) — nunca tocaram a entrada |
| `SIGNAL_INVALIDATED` | **5** | 27,8% | `BTC` (`#1` 5m57s, `#2` 6m59s, `#3` 19m23s), `ETH` (`#9` 18m50s, `#12` 2m45s) |
| `REPLACED` | **3** | 16,7% | `NEAR` (`#10` 3m22s), `BTC` (`#16` 2m57s, `#17` 4m00s) |

#### 2. Quebras Padrão (`n = 1` fechado)
- **Instantânea (`< 1s`) vs Atrasada (`>= 1s`):** `0` instantâneas / `1` atrasada (`#4 SOL LONG`, `55,2s`, `-$6,77`).
- **Score de entrada (`|score|`):** `1` no piso `|score| == 30` (`#4 SOL`, `-$6,77`) / `0` acima de `30`. *(Nas 17 não-executadas: `7` com `|score| == 30` e `10` com `|score|` entre `31` e `39`.)*
- **Por moeda (executadas / armadas):** `SOL` 1/1 (`-$6,77`), `BTC` 0/9, `ETH` 0/5, `NEAR` 0/3.
- **Por direção (executadas / armadas):** `LONG` 1/12 (`-$6,77`), `SHORT` 0/6.
- **Por motivo de fechamento:** `SL_FULL` = 1 (`-$6,77`).

### Novos Problemas Diagnosticados (Relatório #3)
- **P9 — `BREAKOUT_MOMENTUM` bloqueado silenciosamente após `M5`/`M8` (semântica de gatilho invertida):** no `SimBotEngine`, `isPriceInImmediateFillRegion` e `crossedTrigger` tratam toda ordem `LONG` como limite (`price <= entryTriggerPrice`) e toda `SHORT` como limite (`price >= entryTriggerPrice`). Como `BREAKOUT_MOMENTUM LONG` coloca `breakTrigger` acima do spot (`spot * 1.004`) e `breakStop` em `~spot * 0.995` (`-0,50%` do spot), o motor tenta preenchê-lo imediatamente no spot e o rejeita por `immediateStopDistancePct (0,50%) < minStopDistancePct (0,80%)`. Além de zerar os fills imediatos, um breakout real deveria disparar apenas ao **romper** o gatilho (`price >= trigger` no LONG / `price <= trigger` no SHORT).
- **P10 — Estrangulamento de preenchimento no `CONSERVATIVE_PULLBACK` (`94,4%` das ordens sem fill):** com `pullbackHigh <= spot * 0.998` / `pullbackCenter <= spot * 0.996` (`-0,4%` a `-1,0%` longe do preço), a expiração curta de **`20m`** (`1,33` candle de `15m`) expirou **50% das ordens (`9/18`)** antes de o recuo acontecer. E quando o recuo finalmente chegava minutos depois, o próprio pullback derrubava o score de curto prazo abaixo de `30` (zero histerese), causando parte dos `5` cancelamentos por `SIGNAL_INVALIDATED`.

### Novos Itens de Backlog (Pós-Relatório #3)
- [x] **M9 — Corrigir semântica de gatilho `BREAKOUT_MOMENTUM` (stop-entry vs limit-entry):** *(aplicado em 2026-12-22 em `SimBotEngine`: `isPriceInImmediateFillRegion`, `evaluateArmedTrade` e `evaluateArmedOrderRenewal` diferenciam `BREAKOUT_MOMENTUM` de `CONSERVATIVE_PULLBACK`, fazendo breakouts dispararem apenas no rompimento real `price >= trigger` no LONG / `price <= trigger` no SHORT, sem falso fill imediato no spot e preservando stop `>= 0,80%` no gatilho)*
- [x] **M10 — Calibrar conversão de `CONSERVATIVE_PULLBACK` para candles de `15m`:** *(aplicado em 2026-12-22 em `SimBotModels`, `SimBotEngine` e `TradingConfluenceSetupBuilder`: `ADVANCED.expirationMillis` elevado de `20m` → `45m`; histerese de `5` pontos na revalidação de fill atrasado `delayedFillScoreHysteresis = 5` mantendo direção e `1h` alinhados; limite da zona de pullback aproximado para `0,10%` do spot `0.999`/`1.001` quando o suporte/resistência já está junto ao preço)*
- [x] **M11 — Regra disciplinada de Entrada a Mercado (`MARKET_MOMENTUM`):** *(aplicado em 2026-12-22 em `SimBotModels` e `SimBotEngine`: nos perfis `ADVANCED` (`score >= 35`) e `MODERATE` (`score >= 40`), setups `READY` novos alinhados ao `1h`, sem conflito, em regime direcional `TRENDING_UP`/`TRENDING_DOWN`/`SQUEEZE_BREAKOUT`, sem alertas de exaustão/armadilha (`OVEREXTENDED_*`, `SPOOFING_RISK`, `SHORT_TRAP_RISK`) e com stop `>= 0,80%` + `R:R líquido` válidos no preço spot são promovidos para `MARKET_MOMENTUM` com execução imediata; `CONSERVATIVE` segue 100% em pullback)*

---

## Relatório #4 — Primeira Rodada Limpa Pós-`M9`–`M11` (2026-12-22 → 2026-12-23)

### Metadados da Execução
- **Janela observada:** `2026-12-22T12:36:19Z` → `2026-12-23T10:15:55Z` (~21h40 contínuas em conta limpa pós-reset, IDs `#1`–`#52`)
- **Itens do backlog ativos:** **`M0` + `M1` + `M2` + `M3` + `M4` + `M5` + `M6` + `M7` + `M8` + `M9` + `M10` + `M11`** *(mais `ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT`: taxas maker/taker + slippage/spread realistas)*
- **Perfil:** `ADVANCED` (`minScore = 30`, `marketEntryMinScore = 35`, `minStopDistancePct = 0.80%`, `minNetRiskReward = 1.10`, `expirationMillis = 45m`, `delayedFillScoreHysteresis = 5`, `stopLossCooldownMillis = 15m`, filtro HTF `1h` ativo)
- **Moedas observadas nos registros:** `BTC`, `ETH`, `HYPE`, `NEAR`, `SOL`
- **Estabilidade em background:** `hadAppPause = false` em **52/52** registros (100% estável)
- **Total de registros no JSON:** **52** — **9 `CLOSED`** (17,3%), **2 `EXECUTED` em aberto** (`#41 BTC LONG` `-$0,35` e `#47 ETH LONG` `-$0,31`, levando a conversão total preenchida para **11/52 = 21,2%**), **1 `OPEN` (`ARMED`)** (`#52 NEAR LONG`), **2 `EXPIRED`** (3,8%, em exatos `45m00s`), **13 `REPLACED`** (25,0%) e **25 `SIGNAL_INVALIDATED`** (48,1%)

### Delta vs Relatórios Anteriores
| Métrica | #1 Baseline (n=21) | #2 Limpo M0–M4 (n=6) | #3 Limpo M0–M8 (n=1) | **#4 Limpo M0–M11 (n=9)** | Leitura |
|---|---:|---:|---:|---:|---|
| Conversão preenchida (`CLOSED`+`EXECUTED`) | 23/32 (71,9%) | 7/193 (3,6%*) | 1/18 (5,6%) | **11/52 (21,2%)** | **`M9`–`M11` destravaram o funil** (`+15,6 pp` vs #3) |
| Taxa de `EXPIRED` | 6,3% | 2,6% | **50,0%** (9/18) | **3,8%** (2/52) | **`M10` (`45m`) eliminou estrangulamento por expiração** |
| Trades fechados | 21 (7W/14L) | 6 (3W/3L) | 1 (0W/1L) | **9 (1W/8L)** | Amostra pequena, dominada por 1 único cluster de topo |
| Win Rate | 33,33% | 50,00% | 0,00% | **11,11%** | Puxado para baixo por upgrades tardios (`isMarketUpgrade`) |
| Net PnL / Retorno % | -$24,05 (-2,41%) | -$0,82 (-0,08%) | -$6,77 (-0,68%) | **-$15,86 (-1,59%)** | 87% do prejuízo veio de 1 trade (`#30 BTC -$13,83`) |
| Lucro bruto / Prejuízo bruto | +$10,27 / -$34,33 | +$6,33 / -$7,15 | $0 / -$6,77 | **+$14,94 / -$30,79** | 1 único `TP2` (`#2 BTC`) cobriu ~50% de 8 stops |
| Ganho médio / Perda média | +$1,47 / -$2,45 | +$2,11 / -$2,38 | — / -$6,77 | **+$14,94 / -$3,85** | Sem `#10` (`-$0,03`), perda média = `-$4,39` |
| **Payoff / R:R realizado** | **0,60** | **0,89** | — | **3,88** *(3,40 sem `#10`)* | **Maior evolução estrutural do bot até hoje** |
| Profit Factor / Expectancy | 0,30 / -$1,15 | 0,89 / -$0,14 | 0,00 / -$6,77 | **0,49 / -$1,76** | Payoff alto, mas acerto derrubado por `P11` |
| Max Drawdown | 2,84% | — | 0,68% | **2,60%** | Controlado frente a 8 stops consecutivos |
| Avg MFE / Avg MAE | +0,53% / -0,51% | +0,70% / -0,27% | +0,50% / -1,16% | **+0,78% / -1,37%** | Maior Avg MFE da série; zero micro-stops `< 0,80%` |

### Quebras Analíticas (Relatório #4, n=9 fechados / 52 totais)

#### 1. Funil de Execução das 52 Ordens
| Status / Motivo | Quantidade | % | Detalhes |
|---|---:|---:|---|
| `CLOSED` | **9** | 17,3% | 1 `TP2` (`+$14,94`) + 8 `SL_FULL` (`-$30,79`, incluindo `#10 NEAR` em `-$0,03`) |
| `EXECUTED` (em aberto) | **2** | 3,8% | `#41 BTC LONG` (`MARKET_MOMENTUM`, score 35, `-$0,35`, MAE `-1,66%`); `#47 ETH LONG` (`MARKET_MOMENTUM`, score 37, `-$0,31`, MAE `-0,68%`) |
| `OPEN` (`ARMED`) | **1** | 1,9% | `#52 NEAR LONG` (`BREAKOUT_MOMENTUM`, `SQUEEZE_BREAKOUT`, score 33) |
| `EXPIRED` (`45m00s`) | **2** | **3,8%** | `#14 HYPE` e `#15 NEAR` *(queda drástica vs 50,0% no #3)* |
| `CANCELLED / REPLACED` | **13** | 25,0% | `#6,#11,#28,#29,#31,#33,#35,#38,#39,#40,#45,#46,#51` — 7 deles foram upgrades `ARMED → MARKET_MOMENTUM` |
| `CANCELLED / SIGNAL_INVALIDATED` | **25** | 48,1% | Espaçados normalmente (zero loops rápidos — `M6` intacto) |

#### 2. Tempo até execução (`executedAt - openedAt`)
| Tipo de preenchimento | Trades | Vitórias | Win Rate | Net PnL | Trades |
|---|---:|---:|---:|---:|---|
| Instantânea (`< 1s`, todas `MARKET_MOMENTUM`) | 6 | 1 | 16,7% | -$9,76 | `#2 +$14,94`, `#12 -$4,46`, `#30 -$13,83`, `#32 -$3,44`, `#34 -$1,53`, `#36 -$1,44` |
| Atrasada (`>= 1s`) | 3 | 0 | 0,0% | -$6,09 | `#10 NEAR` (`5m54s`, `-$0,03`), `#37 SOL` (`5m07s`, `-$4,22`), `#43 HYPE` (`17,6s`, `-$1,84`) |

#### 3. Score de entrada (`|score|`)
| Faixa | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| `|score| == 30` (piso exato) | 3 (`#10,#37,#43`) | 0 | 0,0% | -$6,09 |
| `|score| > 30` (`35`–`43`) | 6 (`#2,#12,#30,#32,#34,#36`) | 1 | 16,7% | -$9,76 |

#### 4. Por Estilo & Regime *(Destaque Crítico: Fresh vs `isMarketUpgrade`)*
| Estilo / Origem | Regime | Trades | Vitórias | Win Rate | Net PnL | Observação |
|---|---|---:|---:|---:|---:|---|
| `MARKET_MOMENTUM` *(Fresh)* | `SQUEEZE_BREAKOUT` | **1** | **1** | **100,0%** | **+$14,94** | `#2 BTC LONG`, MFE `+4,05%`, `TP2` |
| `MARKET_MOMENTUM` *(via `isMarketUpgrade`)* | `SQUEEZE_BREAKOUT` | 1 | 0 | 0,0% | -$4,46 | `#11 → #12 ETH SHORT` |
| `MARKET_MOMENTUM` *(via `isMarketUpgrade`)* | `TRENDING_UP` | **4** | **0** | **0,0%** | **-$20,24** | `#29→#30 BTC`, `#31→#32 HYPE`, `#33→#34 SOL`, `#35→#36 ETH` *(todos no mesmo topo em 37 min!)* |
| `BREAKOUT_MOMENTUM` | `TRENDING_DOWN` | 1 | 0 | 0,0% | -$0,03 | `#10 NEAR SHORT` (MFE `+1,14%`, MAE `-0,19%`, protegido por `M4`) |
| `CONSERVATIVE_PULLBACK` | `TRENDING_UP` / `RANGING` | 2 | 0 | 0,0% | -$6,06 | `#37 SOL -$4,22` (`TRENDING_UP`), `#43 HYPE -$1,84` (`RANGING`) |

> **Fato decisivo:** somando os 5 `isMarketUpgrade` fechados (`0/5 = 0% WR`, **`-$24,70`**) aos 2 ainda em aberto (`#40→#41 BTC -$0,35` e `#46→#47 ETH -$0,31`), **100% dos 7 upgrades de ordem armada para entrada a mercado ficaram negativos**, enquanto o único `MARKET_MOMENTUM` nativo (`#2 BTC`) rendeu **`+$14,94`**.

#### 5. Por moeda
| Moeda | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| BTC | 2 | 1 | 50,0% | **+$1,11** (`#2 +$14,94`, `#30 -$13,83`) |
| NEAR | 1 | 0 | 0,0% | -$0,03 (`#10`) |
| HYPE | 2 | 0 | 0,0% | -$5,28 (`#32 -$3,44`, `#43 -$1,84`) |
| SOL | 2 | 0 | 0,0% | -$5,75 (`#34 -$1,53`, `#37 -$4,22`) |
| ETH | 2 | 0 | 0,0% | -$5,90 (`#12 -$4,46`, `#36 -$1,44`) |

#### 6. Por direção
| Direção | Trades | Vitórias | Win Rate | Net PnL |
|---|---:|---:|---:|---:|
| LONG | 7 | 1 | 14,3% | -$11,36 |
| SHORT | 2 | 0 | 0,0% | -$4,49 |

#### 7. Por motivo de fechamento
| Motivo | Trades | Net PnL | Detalhes |
|---|---:|---:|---|
| `TP2` | 1 | **+$14,94** | `#2 BTC LONG` (MFE `+4,05%`) |
| `SL_FULL` | 8 | -$30,79 | Inclui `#10 NEAR` (`-$0,03`, MFE `+1,14%`, MAE `-0,19%` — parada após profit-lock `M4`) |

### Validação dos Invariantes Anteriores (`M3`–`M10`)
- **`hadAppPause`:** `0/52` (`false`) — estabilidade 100%.
- **Cooldown pós-stop (`M3`, `15m` na mesma moeda):** **0 violações** (intervalos reais após stop: SOL `28m53s`, HYPE `1h26m`, BTC `21m51s`).
- **Micro-stops `< 0,80%` (`M5`/`M8`):** **0 violações** (todos os 7 stops cheios tiveram MAE entre `-0,94%` e `-2,47%`).
- **Loop `SIGNAL_INVALIDATED` (`M6`):** **0 ocorrências**.
- **Devoluções `MFE >= 0,90%` (`M4`):** **1 caso parcial** (`#10 NEAR SHORT`, MFE `+1,14%` → `-$0,03`) — a trava de lucro salvou o trade de um stop cheio, mas faltou `~0,05%` de margem para cobrir fricção realista (`0,35%`) e o motivo saiu incorretamente como `SL_FULL`.

### Novos Problemas Diagnosticados (Relatório #4)
- **P11 — `isMarketUpgrade` perseguindo topos em `TRENDING_UP` + rajada correlacionada de 4 `LONG`s simultâneos:** quando uma ordem `CONSERVATIVE_PULLBACK` ou `BREAKOUT_MOMENTUM` fica armada e o preço sobe por `60s`, o `isMarketUpgrade` substitui a espera por uma entrada a mercado tardia exatamente no pico do esticamento. Entre `22:51` e `23:28 UTC`, o bot disparou **4 `LONG`s simultâneos via upgrade** (`#30 BTC`, `#32 HYPE`, `#34 SOL`, `#36 ETH`), todos com `0% WR` (`-$20,24`), sendo dois deles (`#34 SOL`, `#36 ETH`) com **`0,00%` de MFE** (reversão imediata no tick seguinte). No total, `isMarketUpgrade` fez **`0/5` fechados (`-$24,70`)** + `2` abertos no negativo.
- **P12 — Assimetria de perda por stop excessivamente largo no `MARKET_MOMENTUM` (`#30 BTC -$13,83` = 45% de todo o prejuízo bruto):** como `MAX_MARKET_STOP_DISTANCE_PCT` permite stops até `2,60%`–`4,0%`, o `#30 BTC` entrou longe do suporte estrutural (`MAE -2,47%`) com `~50%` de exposição, perdendo sozinho `-$13,83` enquanto os outros 6 stops cheios perderam entre `-$1,44` e `-$4,46`.
- **P13 — Buffer de Break-Even (`0,30%`) ligeiramente abaixo da fricção realista (`~0,35%`) + rótulo `SL_FULL` em stop protegido:** no `#10 NEAR SHORT` (MFE `+1,14%`), a trava `M4` moveu o stop para `+0,30%`, mas com taxa taker + slippage de entrada e de stop (`REALISTIC_CRYPTO_DEFAULT` ≈ `0,35%`), o fechamento resultou em `-$0,03` e ainda foi classificado como `SL_FULL` (acionando desnecessariamente o cooldown longo de `15m` pós-stop).

### Novos Itens de Backlog Implementados (Pós-Relatório #4)
- [x] **M12 — Desativar `isMarketUpgrade`, restringir `MARKET_MOMENTUM` a entradas limpas e limitar exposição correlacionada na mesma direção:** `isMarketUpgrade` removido em `evaluateArmedOrderRenewal` (`allowMarketPromotion = false`), impedindo conversão tardia de ordens `ARMED` em compras a mercado; em `TRENDING_UP`/`TRENDING_DOWN`, `MARKET_MOMENTUM` agora exige convicção maior (`marketTrendEntryMinScore`: `42` no `ADVANCED`, `45` no `MODERATE`; `SQUEEZE_BREAKOUT` mantém `35`/`40`) e extensão máxima de `<= 1,0%` acima/abaixo do gatilho estrutural de pullback `15m` (`maxMarketStructureExtensionPct`); exposição simultânea na mesma direção limitada entre moedas distintas via `maxSameDirectionCoins` (`1` Conservador, `2` Moderado, `2` Avançado).
- [x] **M13 — Estreitar teto de distância de stop em `MARKET_MOMENTUM` (`MAX_MARKET_STOP_DISTANCE_PCT` → `1,80%`):** substituído o teto expansível por ATR (`2,60%`–`4,0%`) por um teto rígido de **`1,80%`** do preço à vista até o stop estrutural em `buildEligibleMarketMomentumCandidate`, evitando entradas a mercado longe do suporte/resistência (como `#30 BTC`, `-$13,83`) e fazendo fallback automático para ordem limite `CONSERVATIVE_PULLBACK`.
- [x] **M14 — Ajustar buffer de Break-Even para fricção realista (`~0,42%`) e garantir rótulo `DEFENSIVE_BE`:** corrigida a omissão de `stopFrictionRate` em `evaluatePreTp1ProfitLock` e `evaluatePreTp1DefensiveStop`, adicionado colchão `BE_TICK_OVERSHOOT_BUFFER_RATE = 0,05%` (`5 bps`) sobre `ExchangeExecutionConfig` (`~0,42%` em `REALISTIC_CRYPTO_DEFAULT`, teto `35%` do `tp1Span`), e endurecida a classificação `isDefensiveBe` em `evaluateOpenTrade` para que qualquer stop pré-TP1 já movido para/além do `avgEntryPrice` feche estritamente como `DEFENSIVE_BE` (nunca `SL_FULL`, evitando cooldown de `15m`).

---

## Upgrades de Engenharia — Auditoria Freqtrade vs SimBot (`S0`, `P0`, `P1`, `P2`)

Implementados em `2026-12-23` sem novos controles na UI, mantendo `SimBotEngine` e `SimBotProtectionEngine` 100% Kotlin puro e `SimBotDatabase` v3 com migrações explícitas:

- **`S0` (Cálculo dos Sinais):** correções de base em `WhaleOrderBookAnalyzer`, `TradingConfluenceSetupBuilder` (Wilder ATR e `TP1` de fallback) e `TradingConfluenceCalculator`.
- **`P0` (Integridade & Proteções):** remoção de `.fallbackToDestructiveMigration()` + `MIGRATION_1_2` (v2); `scoreBucket()` corrigido (`30-34`, `35-44`, `<30`) + JSON enriquecido; kill-switch diário em janela móvel `24h` com PnL não realizado; `SimBotProtectionEngine` puro + tabela `sim_pair_locks`.
- **`P1` (Execução Segura & Precisão Quantitativa):** consumo de `ExchangeOrderAck` (cancelamento/cooldown em entrada `REJECTED` e fechamento de emergência em stop protetivo rejeitado); sizing simétrico por slot (`equityUsd / maxConcurrentPositions`) com teto de risco `1.15x` em gap; preempção de `ARMED` estagnadas (`findPreemptableArmedTrade`); `HigherTimeframeTrend.UNKNOWN` no warm-up `1h` e teto `1.8x` em `SQUEEZE_BREAKOUT`; ATR ao vivo no trailing, `PRE_TP1_PROFIT_LOCK` vs `DEFENSIVE_BE` e `TIME_STOP` pré-TP1; persistência de `sim_coin_cooldowns` e `clientOrderId`/`exchangeOrderId` via `MIGRATION_2_3` (v3); `SimBotReplayHarness`, `SimBotP1InvariantsTest` e `LookaheadAndRecursiveStabilityTest`.
- **`P2` (Ciclo Global, Métricas Institucionais & Prontidão Live):** `sharpeRatio`, `sortinoRatio`, `calmarRatio`, `sqn`, `maxDrawdownDurationMinutes`, `maxConsecutiveLosses`, `byFillType` e `byHtfAlignment` em `SimCalibrationReport` + `exportJson()`; ciclo global *exits-before-entries* (`SimBotSessionManager.processGlobalBatch()`); reconciliação de boot (`reconcileWithExchangeSnapshot()`); máquina `ExchangeOrderLifecycleState` e helper `computeStopLimitPrice` (`stoplossOnExchangeLimitRatio = 0.995`).

---

## Relatório #5 — Pós-M12..M14 + Upgrades S0..P2 (2026-12-24 → 2026-12-25)

### Metadados da Execução
- **Janela observada:** `2026-12-24T04:33:30.791Z` (`#1 BTC`) → `2026-12-25T13:02:59.532Z` (`#67 SOL`) (~**32h30m** contínuas)
- **Perfil:** `ADVANCED` (`M0`–`M14` e upgrades `S0`–`P2` ativos)
- **Moedas monitoradas:** `BTC`, `ETH`, `HYPE`, `NEAR`, `SOL`
- **Estabilidade em background:** `hadAppPause = false` em **67/67** registros (100% estável)
- **Total de registros no JSON:** `67` (`6` `CLOSED`, `1` `OPEN` `#67 SOL LONG`, `60` `CANCELLED`/`EXPIRED`)
- **Observação de telemetria:** no meio da janela (a partir de `#35`, `2026-12-24T20:49Z`), passou a aparecer o novo formato `eventDetail` (`entrada $X · preço $Y (±Z%)`), permitindo auditar exatamente a causa de cada cancelamento/expiração.

### KPIs Principais (e Delta vs Relatório #4 Limpo, n=9)
| Métrica | Relatório #5 | Delta vs #4 |
|---|---:|---:|
| Trades fechados | **6** (5W / 1L) | -3 *(taxa de execução 9,0% fechados / 10,4% c/ aberto vs 21,2%)* |
| Win Rate | **83,33%** | **+72,22 pp** *(11,11% → 83,33%)* |
| Net PnL / Retorno | **+$6,38 (+0,64%)** | **+$22,24 (+2,23 pp)** *(de -$15,86)* |
| Taxas totais | $2,2278 | — |
| Profit Factor | **3,28** | **+2,79** *(de 0,49)* |
| Expectancy por trade | **+$1,06** | **+$2,82** *(de -$1,76)* |
| Max Drawdown | **0,28%** (180m) | **-2,32 pp** *(de 2,60%)* |
| Sharpe / Sortino / Calmar / SQN | 0,4316 / 0,9342 / 2,2889 / 1,0483 | — |
| Máx. perdas consecutivas | 1 | — |
| Duração média | 116,33m | — |
| R:R planejado médio / R realizado médio | 2,02 / **0,49** | — |
| Lucro bruto / Prejuízo bruto | +$9,19 *(arred. $0,01)* / -$2,80 | — |
| Ganho médio / Perda média | +$1,84 / -$2,80 | — |
| **Payoff / R:R realizado (`avgWin / |avgLoss|`)** | **0,66** | menor que #4 (3,88) por travas antecipadas pré-TP1 |
| TP1 / TP2 Hit Rate | 33,33% (2/6) / 16,67% (1/6) | — |
| Avg MFE / Avg MAE | **+1,70% / -0,41%** | **melhor da série** *(vs +0,78% / -1,37%)* |

### Trades Fechados (6)
| ID | Moeda | Dir. | Estilo | Regime | Score | Latência | Entrada → Saída | Motivo | Fees | PnL | MFE / MAE |
|---:|---|---|---|---|---:|---:|---|---|---:|---:|---|
| #1 | BTC | LONG | `MARKET_MOMENTUM` | `SQUEEZE_BREAKOUT` | 41 | 0ms | 47191,59 → 47461,24 | `PRE_TP1_PROFIT_LOCK` | $0,4013 | +$0,74 | +1,54% / -0,19% |
| #6 | NEAR | LONG | `CONSERVATIVE_PULLBACK` | `SQUEEZE_BREAKOUT` | 30 | 48,2s | 2,206 → 2,251 *(TP1)* | `TP1_TRAILING` | $0,3376 | +$3,63 | +2,95% / 0,00% |
| #16 | ETH | LONG | `MARKET_MOMENTUM` | `SQUEEZE_BREAKOUT` | 46 | 0ms | 1564,35 → 1569,53 | `DEFENSIVE_BE` | $0,4024 | +$0,26 | +0,84% / -0,46% |
| #20 | SOL | LONG | `BREAKOUT_MOMENTUM` | `SQUEEZE_BREAKOUT` | 41 | 61,0s | 61,20 → 61,52 | `PRE_TP1_PROFIT_LOCK` | $0,4025 | +$0,65 | +1,60% / -0,39% |
| #25 | BTC | LONG | `CONSERVATIVE_PULLBACK` | `TRENDING_UP` | 31 | 383,9s | 49575,41 → 48973,51 *(SL 49015,17)* | `SL_FULL` | $0,3599 | -$2,80 | +0,67% / -1,14% |
| #33 | SOL | LONG | `CONSERVATIVE_PULLBACK` | `TRENDING_DOWN` | 30 | 414,4s | 59,74 → 61,29 *(TP1)* | `TP2` | $0,3241 | +$3,91 | +2,59% / -0,30% |

*Aberto ao final da janela:* `#67 SOL LONG` (`BREAKOUT_MOMENTUM`, `SQUEEZE_BREAKOUT`, score `52`, entrada `62,20`, SL `61,55`, TP1 `63,57`, TP2 `64,42`).

### Quebras Obrigatórias
- **Latência de execução (`byFillType`):**
  - `INSTANT (<1s)`: **2** (100,00% WR, `+$1,00`, PF `99,90`)
  - `DELAYED (>=1s)`: **4** (75,00% WR, `+$5,38`, PF `2,92`)
- **Faixa de Score:**
  - `|score| == 30`: **2** (`#6 +$3,63`, `#33 +$3,91` → 100% WR, `+$7,54`)
  - `|score| > 30`: **4** (`#1 +$0,74`, `#16 +$0,26`, `#20 +$0,65`, `#25 -$2,80` → 75% WR, `-$1,15`)
  - Buckets do relatório: `30-34` (3, 66,67% WR, `+$4,73`), `35-44` (2, 100% WR, `+$1,39`), `45-54` (1, 100% WR, `+$0,26`).
- **Por Moeda:** `SOL` 2 (2W, `+$4,56`), `NEAR` 1 (1W, `+$3,63`), `ETH` 1 (1W, `+$0,26`), `BTC` 2 (1W/1L, `-$2,06`), `HYPE` 0 fechados.
- **Por Direção:** `LONG` 6 (5W/1L, 83,33% WR, `+$6,38`); `SHORT` 0 fechados (`#35`, `#37`, `#38` NEAR SHORT canceladas).
- **Por Estilo:** `CONSERVATIVE_PULLBACK` 3 (66,67% WR, `+$4,73`, PF `2,69`), `MARKET_MOMENTUM` 2 (100% WR, `+$1,00`), `BREAKOUT_MOMENTUM` 1 (100% WR, `+$0,65`).
- **Por Regime:** `SQUEEZE_BREAKOUT` 4 (100% WR, `+$5,28`), `TRENDING_DOWN` 1 (100% WR, `+$3,91`), `TRENDING_UP` 1 (0% WR, `-$2,80`).
- **Por Motivo de Fechamento:** `PRE_TP1_PROFIT_LOCK` 2 (`+$1,39`), `TP1_TRAILING` 1 (`+$3,63`), `DEFENSIVE_BE` 1 (`+$0,26`), `TP2` 1 (`+$3,91`), `SL_FULL` 1 (`-$2,80`).
- **Por Alinhamento HTF (`byHtfAlignment`):** **`UNKNOWN` em 6/6 (100%)** — ver item `P14`.

### Funil das 60 Ordens Canceladas / Expiradas
- **`EXPIRED` (45m):** **21** (`31,3%` de 67) — `#2, #9, #11, #12, #15, #18, #27, #34, #36, #42, #43, #45, #46, #49, #52, #55, #56, #57, #62, #64, #65`.
- **`REPLACED`:** **13** (`19,4%` de 67) — **8** renovações reais (`#3, #29, #30, #37, #41, #47, #59, #63`) + **5** rotuladas como `"Ordem aberta fechada manualmente"` (`#4, #7, #8, #50, #51`) — ver item `P15`.
- **`SIGNAL_INVALIDATED`:** **26** (`38,8%` de 67):
  - **Tocou Stop antes da entrada (`9`, todas `BREAKOUT_MOMENTUM`, distância ≈ `±1,05%`–`1,09%`):** `#10, #13, #23, #26, #35, #38, #53, #61, #66`.
  - **Score caiu no gatilho (`15`, piso `±25`):** `#5 (10), #14 (24), #17 (14), #21 (20), #22 (21), #28 (5), #31 (24), #32 (4), #39 (8), #40 (22), #44 (20), #48 (8), #54 (21), #58 (16), #60 (5)`. **7 de 15** caíram para `20–24` (apenas 1–5 pts abaixo de `±25`).
    - *Caso observado em tela (`#31 SOL LONG`, entrada `59,70`):* invalidada a `$59,80 (+0,17%)` por score `24` (1 pt abaixo do piso `±25`). Apenas 3 minutos depois, abriu `#33 SOL LONG` (`59,74`), que bateu **`TP2` (`$61,29`, `+$3,91`)**.
  - **Direção virou no gatilho (`2`):** `#19 (Score -9)`, `#24 (Score -14)`.

### Validação de Invariantes Ativas (`M0`–`M14`, `S0`–`P2`)
- **`M12` (fim de `isMarketUpgrade` + `maxSameDirectionCoins = 2`):** **CONFIRMADO** — 0 perdas por upgrade tardio e 0 rajadas de 4 LONGs correlacionados.
- **`M13` (teto de stop `1,80%` em `MARKET_MOMENTUM`):** **CONFIRMADO** — maior perda caiu de `-$13,83` (`#30 BTC` no #4) para `-$2,80` (`#25 BTC`), MAE máx `-1,14%`.
- **`M14` (`DEFENSIVE_BE` ~`0,42%` + `PRE_TP1_PROFIT_LOCK`):** **CONFIRMADO** — `#16 ETH` (`+$0,26`), `#1 BTC` (`+$0,74`) e `#20 SOL` (`+$0,65`) encerraram positivos; **0** trades com `MFE >= 0,90%` viraram prejuízo; **0** `SL_FULL` rotulados incorretamente.
- **`M5` / `M8` (sem micro-stops `< 0,80%`):** **CONFIRMADO**.
- **`M6` (sem churn rápido por `SIGNAL_INVALIDATED`):** **CONFIRMADO**.
- **Estabilidade `hadAppPause`:** **0/67 (`false`)**.

### Novos Itens de Backlog Diagnosticados (Pós-Relatório #5 — Pendentes)
- [x] **P14 — `byHtfAlignment` 100% `UNKNOWN` (6/6):** corrigido — `entryHtfTrend` agora é persistido em `SimulatedTrade` / `sim_trades` (`MIGRATION_4_5`, `SimBotDatabase` v5), preenchido em `SimBotEngine.armTrade`, usado diretamente por `SimCalibrationReportBuilder.build` (`htfTrendByTradeId[it.id] ?: it.entryHtfTrend`) e exportado em CSV (`htf_trend`, `htf_alignment`) e JSON (`htfTrend`, `htfAlignment`).
- [x] **P15 — `REPLACED` rotulado como `"Ordem aberta fechada manualmente"` (`#4, #7, #8, #50, #51`):** corrigido — preempção em `SimBotSessionManager` agora chama `SimBotEngine.preemptArmedTrade`, gravando o novo motivo `SimTradeCloseReason.PREEMPTED`, o rótulo/string de UI `simbot_order_price_at_preemption` e detalhe específico com moeda/score do setup substituto e snapshot `entrada $X · preço $Y (±Z%)`, separando preempção de `REPLACED` (renovação) e `MANUAL` (cancelamento manual).
- [ ] **P16 — Gargalo de conversão (`6/67 = 9,0%` fechados):** 21 expirações (`45m`), 15 quedas de score no gatilho (7 entre `20–24`, incl. `#31 SOL`) e 9 `BREAKOUT_MOMENTUM` atingindo SL antes da entrada (`±1,05%`). Aguardar amostra maior (`n >= 20`) e correção de `P14` antes de afrouxar thresholds (`delayedFillScoreHysteresis`, expiração ou stop de breakout).
- [ ] **P17 — R:R realizado (`0,66`) vs planejado (`2,02`) e piso `entryAtrPct` (`0,40%`):** `PRE_TP1_PROFIT_LOCK` encerrou `#1 BTC` (`MFE +1,54% → +$0,74`) e `#20 SOL` (`MFE +1,60% → +$0,65`) antes do `TP1`. Monitorar em amostra maior (`n >= 20`) antes de recalibrar gatilho/buffer da trava pré-TP1.

---

## Relatório #6 — Binance Spot Live Pós-M12..M14 + P14/P15 (2026-12-25 → 2026-12-28)

### Metadados da Execução
- **Modo:** `BINANCE_SPOT_LIVE` (`ED25519`, chave `****Dhfd`, `withdrawalsDisabledConfirmed: true`)
- **Exportado em:** `2026-12-28T15:10:26.687Z` | **Última reconciliação:** `2026-12-28T15:10:09.559Z` | **Permissões verificadas:** `2026-12-24T13:56:34.605Z`
- **Saúde:** `ONLINE` (`usedWeight1m=107`), `lastPauseReason: null`, `isLiveBotActive: true`
- **Capital / Saldo:** `maxAllocatedCapitalUsd = $100,00` (`USDT`) | **`freeUsdt = $16,29`**, `lockedUsdt = $0,00` | `0` posições, `0` ordens e `0` OCOs abertas no snapshot
- **Janela observada:** `2026-12-25T14:27:58.460Z` (`#71 BTC`) → `2026-12-28T04:18:20.360Z` (`#143 HYPE`) (~**61h50m**, IDs `#71`–`#143`)
- **Perfil:** `ADVANCED` (`M0`–`M14`, `S0`–`P2`, `P14` e `P15` ativos; **Spot `LONG`-only**)
- **Moedas monitoradas:** `BTC`, `SOL`, `HYPE`, `NEAR`, `ETH`
- **Estabilidade em background:** `hadAppPause = false` em **65/65** registros (100% estável)
- **Total de registros no JSON:** `65` (`5` `CLOSED`, `60` `CANCELLED`/`EXPIRED`)

### KPIs Principais (e Delta vs Relatório #5 Simulado, n=6)
> *Nota:* bases de capital distintas (`$100` live Spot `LONG`-only no `#6` vs `$1.000` simulado no `#5`), portanto deltas em USD servem apenas como referência de direção; use percentuais, PF e R:R para comparar.

| Métrica | Relatório #6 | Delta vs #5 |
|---|---:|---:|
| Trades fechados | **5** (3W / 2L) | -1 *(fill rate `7,69%` vs `9,0%` fechados / `10,4%` c/ aberto)* |
| Win Rate | **60,00%** | **-23,33 pp** *(83,33% → 60,00%)* |
| Net PnL / Retorno | **-$0,05 (-0,05%)** | -$6,43 (-0,69 pp) |
| Taxas totais | **$0,1011** | **~2× a perda líquida** *(arrasto crítico sobre $100)* |
| Profit Factor | **0,88** | **-2,40** *(de 3,28)* |
| Expectancy por trade | **-$0,01** | -$1,07 |
| Max Drawdown | **0,28%** (**3015m** ≈ 50h15m) | 0,00 pp *(duração +2835m vs 180m)* |
| Sharpe / Sortino / Calmar / SQN | -0,0524 / -0,0757 / -0,1863 / 0,0152 | — |
| Máx. perdas consecutivas | 1 | 0 |
| Duração média | 261,00m | +144,67m |
| R:R planejado médio / R realizado médio | 2,04 / **0,01** | +0,02 / -0,48 |
| Lucro bruto / Prejuízo bruto | +$0,37 / -$0,42 *(SL_FULL no header: -$0,43 por arred.)* | — |
| Ganho médio / Perda média | +$0,123 / -$0,21 | — |
| **Payoff / R:R realizado (`avgWin / |avgLoss|`)** | **0,59** *(0,57 c/ -$0,43)* | **-0,07** *(vs 0,66 no #5)* |
| TP1 / TP2 Hit Rate | **0,00% / 0,00%** | **-33,33 pp / -16,67 pp** |
| Avg MFE / Avg MAE | +0,47% / -0,62% | -1,23 pp / -0,21 pp |

### Trades Fechados (5)
| ID | Moeda | Dir. | Estilo | Regime | Score | ATR | Latência | Entrada → Saída (SL) | Motivo | HTF | Fees | PnL | MFE / MAE |
|---:|---|---|---|---|---:|---:|---:|---|---|---|---:|---:|---|
| #76 | SOL | LONG | `CONSERVATIVE_PULLBACK` | `RANGING` | 34 | 0,50% | 37m28s | 60,74 → 61,60 (SL 60,16 → 61,13) | `PRE_TP1_PROFIT_LOCK` | `BULLISH`/`ALIGNED` | $0,0177 | **+$0,23** | +1,42% / -0,30% |
| #94 | BTC | LONG | `MARKET_MOMENTUM` | `SQUEEZE_BREAKOUT` | 36 | 0,40% | 0ms | 50068,18 → 49349,97 (SL 49349,97) | `SL_FULL` | `BULLISH`/`ALIGNED` | $0,0333 | **-$0,25** | +0,06% / -1,58% |
| #104 | HYPE | LONG | `BREAKOUT_MOMENTUM` | `SQUEEZE_BREAKOUT` | 43 | 0,40% | 25m59s | 69,33 → 69,70 (SL 68,51 → 69,41) | `PRE_TP1_PROFIT_LOCK` | `NEUTRAL`/`NEUTRAL` | $0,0339 | **+$0,07** | +0,53% / -0,40% |
| #136 | BTC | LONG | `CONSERVATIVE_PULLBACK` | `SQUEEZE_BREAKOUT` | 38 | 0,40% | 22m59s | 49701,78 → 49229,24 (SL 49229,24) | `SL_FULL` | `BULLISH`/`ALIGNED` | $0,0162 | **-$0,17** | +0,34% / -0,80% |
| #139 | NEAR | LONG | `CONSERVATIVE_PULLBACK` | `RANGING` | 30 | 0,50% | 2,3s | 2,181 → 2,1901 (SL 2,161) | `EMERGENCY_CLOSE` | `NEUTRAL`/`NEUTRAL` | $0,0000 | **+$0,07** | 0,00% / 0,00% |

### Quebras Obrigatórias
- **Latência de execução (`byFillType`):**
  - `INSTANT (<1s)`: **1** (0,00% WR, `-$0,25`, PF `0,00`)
  - `DELAYED (>=1s)`: **4** (75,00% WR, `+$0,20`, PF `2,17`)
- **Faixa de Score (`|score|`):**
  - `|score| == 30` (piso exato): **1** (`#139 NEAR`, 100% WR, `+$0,07` — saída de emergência)
  - `|score| > 30`: **4** (`#76 +$0,23`, `#104 +$0,07`, `#136 -$0,17`, `#94 -$0,25` → 50% WR, `-$0,12`)
  - Buckets do relatório: `30-34` (2, 100% WR, `+$0,30`, PF `99,90`), `35-44` (3, 33,33% WR, `-$0,35`, PF `0,17`).
- **Por Moeda:** `SOL` 1 (1W, `+$0,23`), `HYPE` 1 (1W, `+$0,07`), `NEAR` 1 (1W, `+$0,07`), `ETH` 0 fechados, `BTC` 2 (0W/2L, `-$0,42`).
- **Por Direção:** `LONG` 5 (3W/2L, 60% WR, `-$0,05`); `SHORT` 0 (Spot-only).
- **Por Estilo:** `CONSERVATIVE_PULLBACK` 3 (66,67% WR, `+$0,13`, PF `1,74`), `BREAKOUT_MOMENTUM` 1 (100% WR, `+$0,07`, PF `99,90`), `MARKET_MOMENTUM` 1 (0% WR, `-$0,25`, PF `0,00`).
- **Por Regime:** `RANGING` 2 (100% WR, `+$0,30`, PF `99,90`), `SQUEEZE_BREAKOUT` 3 (33,33% WR, `-$0,35`, PF `0,17`).
- **Por Motivo de Fechamento:** `PRE_TP1_PROFIT_LOCK` 2 (`+$0,30`), `SL_FULL` 2 (`-$0,43`), `EMERGENCY_CLOSE` 1 (`+$0,07`).
- **Por Alinhamento HTF (`byHtfAlignment`):** `ALIGNED` 3 (33,33% WR, `-$0,20`, PF `0,54`), `NEUTRAL` 2 (100% WR, `+$0,14`, PF `99,90`) — **0 `UNKNOWN` (`P14` validado)**.
- **Reversões `MFE >= 0,90%`:** **0** perdas (`#76 SOL` chegou a `+1,42%` e travou `+$0,23` em `PRE_TP1_PROFIT_LOCK`, sem atingir `TP1`).
- **Rajadas pós-stop na mesma moeda:** **0** (`#94 BTC` `2026-12-26T03:11Z` → `#136 BTC` `2026-12-28T00:19Z`, ~45h de intervalo).
- **Micro-stops `< 0,80%`:** **0** (`#136 BTC` MAE `-0,80%`, `#94 BTC` MAE `-1,58%`).

### Funil das 60 Ordens Canceladas / Expiradas
- **`EXPIRED` (45m):** **32** (`49,2%` de 65!) — `14` `CONSERVATIVE_PULLBACK` (`#79, #88, #100, #102, #105, #109, #111, #121, #122, #131, #132, #133, #135, #140`) + `18` `BREAKOUT_MOMENTUM` (`#78, #89, #103, #106, #107, #108, #110, #115, #116, #117, #118, #119, #123, #127, #128, #129, #130, #137`). *(Obs.: `#130 SOL` expirou com score `55` e `htfAlignment: COUNTER` / `BEARISH`.)*
- **`REPLACED`:** **5** (`#74, #95, #112, #114, #141` — todas renovações reais de `CONSERVATIVE_PULLBACK`; 0 rotuladas como `"fechada manualmente"`).
- **`SIGNAL_INVALIDATED`:** **23**:
  - **Tocou Stop antes da entrada (`5`, todas `BREAKOUT_MOMENTUM`, `-1,03%` a `-1,13%`):** `#92, #98, #120, #124, #134`.
  - **R:R líquido baixo (`1`):** `#101 ETH` (`0,91 < 1,10`).
  - **Direção virou no gatilho (`4`):** `#73 HYPE (0), #96 NEAR (-6), #97 HYPE (-2), #126 BTC (-2)`.
  - **Score caiu abaixo de `±25` (`13`):** `#71 (24), #75 (13), #77 (2), #81 (8), #85 (2), #87 (24), #91 (8), #99 (20), #113 (24), #125 (12), #138 (16), #142 (13), #143 (24)` — **5/13** caíram para `20–24`, sendo **4** exatamente em `24` (1 pt abaixo do piso `±25`).

### Validação de Invariantes Ativas e Causas Verificadas em Código
- **`P14` (HTF `byHtfAlignment`):** **CONFIRMADO** — 0/5 `UNKNOWN`.
- **`P15` (preempção vs `REPLACED`):** **CONFIRMADO** — 0 `REPLACED` rotulados erroneamente como `"fechada manualmente"`.
- **`M12` / `M13` / `M14` / `M5` / `M8`:** **CONFIRMADOS** — 0 reversões de `MFE >= 0,90%`, 0 micro-stops `< 0,80%`, 0 rajadas pós-stop e `hadAppPause = false` em **65/65**.
- **Causa verificada — `#139 NEAR` (`EMERGENCY_CLOSE`, `closedAt == executedAt`, `feesUsd: 0,0000`):** em `BinanceLiveExecutionManager.placeProtectiveOcosOrEmergencyExit()` (linhas 785–828), se qualquer perna OCO falha/é rejeitada logo após o fill, o gerenciador executa `emergencyMarketSell()` no mesmo timestamp, grava `EMERGENCY_CLOSE` (`SYNC_OCO_FAILED`) e pausa o bot (`OCO_FAILED`, limpo quando o usuário retomou `isLiveBotActive: true`). O `feesUsd: 0,0000` decorre de `BinanceSpotExecutionGateway.kt` (linhas 555–563), que só converte comissões em `USDT`, `USDC` ou `baseAsset` (retornando `0.0` para taxas em **BNB** ou `fills` vazio).
- **Causa verificada — `#104 HYPE` (`PRE_TP1_PROFIT_LOCK` com `mfePct: 0,53%`):** `BinanceLiveExecutionManager.kt` (linha 525) elevou o stop para acima da entrada (`68,51 → 69,41`, ~`+0,115%`) durante a proteção defensiva e, ao reconciliar o fechamento das OCOs (linha 969), classificou `!tp1Hit && currentStopLossPrice > avgEntryPrice` como `PRE_TP1_PROFIT_LOCK` (mesmo quando a origem foi `DEFENSIVE_BE`).

### Novos Itens de Backlog Diagnosticados (Pós-Relatório #6 — Pendentes)
- [ ] **P18 — Saldo livre `USDT` baixo vs teto configurado (`$16,29` vs `$100,00`):** com `0` posições/ordens/OCOs abertas e `netPnlUsd = -$0,05`, há capital fora de `USDT` (ou saques/ativos paralelos no Spot), restringindo o tamanho das ordens e aumentando o risco de `NOTIONAL` mínimo / falha de OCO. Verificar distribuição da conta Spot antes de escalar.
- [ ] **P19 — Telemetria de taxa e `OCO_FAILED` no fluxo Live (`#139 NEAR` / `#104 HYPE`):** (a) ~~converter comissões em `BNB` (via preço de mercado/ticker) em `BinanceSpotExecutionGateway.kt` em vez de gravar `0.0`~~ *(aplicado em 2026-12-28: backfill via `/api/v3/myTrades` quando `fills` vier vazio + conversão de `FDUSD`/ativos terceiros como `BNB` via `/api/v3/ticker/price` com cache de 60s, garantindo também desconto real de `baseCommission` na reconciliação de ordens `LIMIT`)*; (b) preservar o motivo exato de `OCO_FAILED` no detalhe/histórico do trade mesmo após retomada; (c) diferenciar `DEFENSIVE_BE` de `PRE_TP1_PROFIT_LOCK` na reconciliação de OCO (`BinanceLiveExecutionManager.kt:969`).
- [ ] **P20 — Funil de expiração agravado (`32/65 = 49,2%` `EXPIRED`, `0%` TP1/TP2):** `BREAKOUT_MOMENTUM` concentrou `18/32` expirações e `5/5` stops antes da entrada; `4/13` cancelamentos por score caíram exatamente em `24` (vs piso `±25`). Manter thresholds atuais até `n >= 20` trades fechados (e junto com `P16`/`P17`, não afrouxar antes de resolver `P18`/`P19`).
- [x] **M15 — Desempilhamento de filtros redundantes & correções críticas Live OCO (2026-12-28):**
  - **`M7` sem dupla penalidade `1h`:** removido `counterTrendMinScoreBoost = 15` em `MODERATE`/`ADVANCED` (`SimBotModels.kt` e `SimBotEngine.kt`), mantendo apenas o headwind único de `-25%` em `TradingConfluenceCalculator` (`CONSERVATIVE` segue bloqueando contra-tendência).
  - **`M8` somente R:R líquido:** removido o filtro bruto redundante `riskRewardRatio >= spec.minRiskReward` em `evaluateSetupWithReason` e `buildEligibleMarketMomentumCandidate`, mantendo `minNetRiskReward` (pós-taxas e fricção) como gate único de execução (`minRiskReward` permanece para exibição na UI e piso de `targetTp1R`).
  - **Bug crítico A (OCO único colapsado no TP1):** `BinanceLiveExecutionManager.reconcileOpenLiveTrade` agora detecta `tp1OrderListId != null && tp2OrderListId == null && !tp1Hit` com `price >= target1Price * 0.995` e fecha como `TP1_TRAILING` em `target1Price` (`tp1Hit = true`), sem classificar lucro como `SL_FULL` nem aplicar cooldown `LIVE_SL_FULL`.
  - **Bug crítico B (venda de emergência rejeitada):** `BinanceLiveExecutionManager.placeProtectiveOcosOrEmergencyExit` verifica `panicAck.status == REJECTED || panicAck.executedQty <= 0.0`; em falha/rejeição, mantém o trade `OPEN` com `remainingQuantity` intacta, `syncStatus = SYNC_OCO_FAILED`, registra alerta urgente e pausa o bot (`OCO_FAILED`).

---

## Relatório #7 — Binance Spot Live Acumulado Pós-M15 + P19a (2026-12-25 → 2026-12-30)

### Metadados da Execução
- **Modo:** `BINANCE_SPOT_LIVE` (`ED25519`, chave `****Dhfd`, `withdrawalsDisabledConfirmed: true`)
- **Exportado em:** `2026-12-30T23:57:59.476Z` | **Última reconciliação:** `2026-12-30T23:57:37.454Z` | **Permissões verificadas:** `2026-12-24T13:56:34.605Z`
- **Saúde:** `ONLINE` (`usedWeight1m=321`), `lastPauseReason: null`, `isLiveBotActive: true`
- **Capital / Saldo:** `maxAllocatedCapitalUsd = $100,00` (`USDT`) | **`freeUsdt = $7,26`**, `lockedUsdt = $0,00` | `2` trades ativos (`1` posição aberta `#357 HYPE` + `1` ordem `OPEN` `#360 NEAR`), `2` ordens abertas na Binance (`HYPEUSDT` `STOP_LOSS_LIMIT` `64,65` e `LIMIT_MAKER` `67,77`, ambas qty `0,109` ≈ `$7,20`) e `1` OCO aberta
- **Janela observada:** `2026-12-25T14:27:58.460Z` (`#71`) → `2026-12-30T23:53:28.515Z` (`#360`) (IDs `#71`–`#360`, acumulado incluindo os 5 fechados do Relatório #6 + **8 novos fechados**)
- **Perfil:** `ADVANCED` (`M0`–`M15`, `S0`–`P2`, `P14`, `P15` e `P19a` ativos na porção final; **Spot `LONG`-only**)
- **Moedas monitoradas:** `BTC`, `SOL`, `HYPE`, `NEAR`, `ETH`
- **Estabilidade em background:** `hadAppPause = false` (sem pausas de lifecycle registradas)
- **Total de registros no JSON:** `178` (`13` `CLOSED`, `2` ativos: `#360 NEAR OPEN` + `#357 HYPE EXECUTED`, `163` `CANCELLED`/`EXPIRED`)

### KPIs Principais (Acumulado vs Relatório #6, e Recorte dos +8 Novos)
| Métrica | Relatório #6 (n=5) | **Relatório #7 Acum. (n=13)** | Delta vs #6 | Novos `#7` (`+8`, s/ #209/#238 = `6`) |
|---|---:|---:|---:|---:|
| Trades fechados | 5 (3W / 2L) | **13** (7W / 6L) | **+8** | 8 (4W / 4L; **4W / 2L limpos**) |
| Cancelados / Expirados | 60 | **163** | +103 | +103 |
| Win Rate | 60,00% | **53,85%** *(63,64% limpo)* | -6,15 pp | 50,00% (**66,67% limpo**) |
| Net PnL / Retorno | -$0,05 (-0,05%) | **-$0,14 (-0,14%)** | -$0,09 (-0,09 pp) | -$0,07 *(soma indiv.)* / **+$0,09 limpo** |
| Taxas totais | $0,1011 | **$0,2563** | +$0,1552 | **$0,1551** *(zero `$0,0000` nos novos)* |
| Profit Factor | 0,88 | **0,86** *(1,04 limpo)* | -0,02 | — |
| Expectancy por trade | -$0,01 | **-$0,01** | $0,00 | — |
| Max Drawdown | 0,28% (3015m) | **0,77%** (7207m) | +0,49 pp | — |
| Sharpe / Sortino / Calmar / SQN | -0,0524 / -0,0757 / -0,1863 / 0,0152 | **-0,0627 / -0,0900 / -0,1749 / -0,3531** | — | — |
| Máx. perdas consecutivas | 1 | **4** | +3 | — |
| Duração média | 261,00m | **121,92m** | -139,08m | — |
| R:R planejado médio / R realizado médio | 2,04 / 0,01 | **2,00 / -0,11** | -0,04 / -0,12 | — |
| Lucro bruto / Prejuízo bruto | +$0,37 / -$0,43 | **+$0,81 / -$0,94** *(arred. $0,01)* | +$0,44 / -$0,51 | — |
| Ganho médio / Perda média | +$0,123 / -$0,21 | **+$0,116 / -$0,157** | — | — |
| **Payoff / R:R realizado (`avgWin / |avgLoss|`)** | **0,59** | **0,74** | **+0,15** | — |
| TP1 / TP2 Hit Rate | 0,00% / 0,00% | **7,69% (1/13) / 0,00%** | **+7,69 pp** (`#331 NEAR`) | — |
| Avg MFE / Avg MAE | +0,47% / -0,62% | **+0,73% / -0,67%** | **+0,26 pp** / -0,05 pp | — |

### Os 8 Novos Trades Fechados (desde o Relatório #6)
| ID | Moeda | Dir. | Estilo / Âncora | Regime | Score | ATR | Latência | Entrada → Saída (SL) | Motivo | HTF | Fees | PnL | MFE / MAE |
|---:|---|---|---|---|---:|---:|---:|---|---|---|---:|---:|---|
| #209 ⚠️ | HYPE | LONG | `CONSERVATIVE_PULLBACK` / `BOLLINGER_BAND` | `RANGING` | 30 | 0,40% | 26m11s | 67,81 → 67,18 *(fechou em **1,12s**)* | **`SL_FULL`** *(suspeito)* | `NEUTRAL`/`NEUTRAL` | $0,0161 | -$0,08 | 0,00% / **0,00%** |
| #231 | NEAR | LONG | `BREAKOUT_MOMENTUM` / `VWAP` | `TRENDING_UP` | 32 | 0,96% | 2m36s | 2,277 → 2,246 (SL 2,246) | `SL_FULL` | `BULLISH`/`ALIGNED` | $0,0237 | -$0,17 | +0,44% / -1,53% |
| #238 ⚠️ | SOL | LONG | `CONSERVATIVE_PULLBACK` / `BOLLINGER_BAND` | `RANGING` | 34 | 0,48% | 34m24s | 58,73 → 58,18 *(fechou em **0,69s**)* | **`SL_FULL`** *(suspeito)* | `NEUTRAL`/`NEUTRAL` | $0,0155 | -$0,08 | 0,00% / **-0,05%** |
| #297 | BTC | LONG | `MARKET_MOMENTUM` / `KELTNER_CHANNEL` | `SQUEEZE_BREAKOUT` | 35 | 0,40% | 0ms | 48687,89 → 48785,73 (SL → 48892,38) | `PRE_TP1_PROFIT_LOCK` | `BULLISH`/`ALIGNED` | $0,0151 | **+$0,01** | +1,02% / -0,40% |
| #298 | NEAR | LONG | `BREAKOUT_MOMENTUM` / `KELTNER_CHANNEL` | `TRENDING_UP` | 30 | 1,05% | 4m18s | 2,467 → 2,475 (SL → 2,477) | `PRE_TP1_PROFIT_LOCK` | `BULLISH`/`ALIGNED` | $0,0156 | **+$0,02** | +1,11% / -0,89% |
| #322 | NEAR | LONG | `CONSERVATIVE_PULLBACK` / `ORDER_BOOK_WALL` | `RANGING` | 30 | 1,14% | 7m25s | 2,437 → 2,399 (SL 2,399) | `SL_FULL` | `BULLISH`/`ALIGNED` | $0,0220 | -$0,18 | +0,36% / -1,62% |
| #331 ✅ | NEAR | LONG | `BREAKOUT_MOMENTUM` / `ORDER_BOOK_WALL` | `SQUEEZE_BREAKOUT` | 31 | 1,10% | 2m56s | 2,474 → 2,537 *(TP1)* | **`TP1_TRAILING`** (`tp1Hit=true`) | `BULLISH`/`ALIGNED` | $0,0218 | **+$0,26** | **+2,95%** / -0,80% |
| #351 | NEAR | LONG | `BREAKOUT_MOMENTUM` / `KELTNER_CHANNEL` | `TRENDING_UP` | 46 | 1,19% | 14m34s | 2,544 → 2,5773 (SL → 2,559) | `PRE_TP1_PROFIT_LOCK` | `BULLISH`/`ALIGNED` | $0,0253 | **+$0,15** | +1,31% / -0,37% |

*Ativos no momento do snapshot:* `#360 NEAR LONG` (`BREAKOUT_MOMENTUM` / `ORDER_BOOK_WALL`, `TRENDING_UP`, `OPEN`, score `41`, ATR `1,15%`, entrada `2,569`, SL `2,537`, TP1 `2,633`, TP2 `2,673`, `BULLISH`/`ALIGNED`) e `#357 HYPE LONG` (`MARKET_MOMENTUM` / `EMA_FAST`, `TRENDING_UP`, `EXECUTED`, score `49`, ATR `0,56%`, entrada `66,06`, SL `64,98`, TP1 `67,77`, TP2 `68,65`, fees `$0,0073`, MFE `+0,33%` / MAE `-0,36%`, `NEUTRAL`/`NEUTRAL`).

### Quebras Obrigatórias (Acumulado, n=13 fechados)
- **Latência de execução (`byFillType`):**
  - `INSTANT (<1s)`: **2** (50,00% WR, `-$0,25`, PF `0,03`)
  - `DELAYED (>=1s)`: **11** (54,55% WR, **`+$0,11`**, PF **`1,16`**)
- **Faixa de Score (`|score|`):**
  - `|score| == 30` (piso exato): **4** (`#139 +$0,07`, `#209 -$0,08` ⚠️, `#298 +$0,02`, `#322 -$0,18` → 50,0% WR, `-$0,17`)
  - `|score| > 30` (`31`–`46`): **9** (`5W / 4L`, 55,6% WR, **`+$0,05`**)
  - Buckets do relatório: `30-34` (8, 50,00% WR, `+$0,06`, PF `1,11`), `35-44` (4, 50,00% WR, `-$0,35`, PF `0,19`), `45-54` (1, 100,00% WR, `+$0,15`, PF `99,90`).
- **Por Moeda:** `NEAR` 6 (4W/2L, 66,7% WR, **`+$0,15`**), `SOL` 2 (1W/1L, 50,0% WR, **`+$0,15`** — 1 stop suspeito `#238`), `HYPE` 2 (1W/1L, 50,0% WR, `-$0,01` — 1 stop suspeito `#209`), `BTC` 3 (1W/2L, 33,3% WR, `-$0,41`), `ETH` 0 fechados.
- **Por Direção:** `LONG` 13 (7W/6L, 53,85% WR, `-$0,14`); `SHORT` 0 (Spot-only).
- **Por Estilo:** **`BREAKOUT_MOMENTUM` 5 (80,00% WR, `+$0,33`, PF `2,90`)** · `CONSERVATIVE_PULLBACK` 6 (33,33% WR, `-$0,22`, PF `0,58` — inclui `#209` e `#238` suspeitos!) · `MARKET_MOMENTUM` 2 (50,00% WR, `-$0,25`, PF `0,03`).
- **Por Âncora (destaque novo):** **`KELTNER_CHANNEL` 3/3 (100% WR, `+$0,18`: `#297`, `#298`, `#351`)**; `EMA_FAST` ativo em `#357 HYPE`.
- **Por Regime:** `TRENDING_UP` 3 (66,67% WR, `-$0,01`, PF `0,97`), `SQUEEZE_BREAKOUT` 5 (60,00% WR, `-$0,09`, PF `0,80`), `RANGING` 5 (40,00% WR, `-$0,05`, PF `0,87`).
- **Por Motivo de Fechamento:** `PRE_TP1_PROFIT_LOCK` 5 (`+$0,48`), `TP1_TRAILING` 1 (`+$0,26`), `EMERGENCY_CLOSE` 1 (`+$0,07`), `SL_FULL` 6 (`-$0,94`, sendo 2 suspeitos = `-$0,16`).
- **Por Alinhamento HTF (`byHtfAlignment`):** `ALIGNED` 9 (55,56% WR, `-$0,12`, PF `0,85`), `NEUTRAL` 4 (50,00% WR, `-$0,02`, PF `0,88`) — **0 `UNKNOWN` (`P14` mantido)**.
- **Reversões `MFE >= 0,90%`:** **0** viraram prejuízo (`#76 +1,42%`, `#297 +1,02%`, `#298 +1,11%`, `#331 +2,95%`, `#351 +1,31%` fecharam todas positivas).
- **Rajadas pós-stop na mesma moeda (`< 15m`):** **0** violações (menores intervalos pós-stop: `NEAR` ~`1h21m` entre `#322` e `#331`).
- **Micro-stops `< 0,80%`:** **0** em stops reais (`-0,80%` a `-1,62%`); `#209` (`0,00%`) e `#238` (`-0,05%`) são falhas de reconciliação, não ruído de mercado.

### Destaques dos 163 Cancelados / Expirados (`+103` desde o #6)
- *Nota de auditoria:* o corpo bruto completo dos 163 registros foi truncado no resumo desta janela; abaixo constam apenas os eventos verificados com ID exato:
  - **Rejeições `-2010: Account has insufficient balance` (5):** `#145` BTC (`LIMIT`), `#146` SOL (`MARKET`), `#147` ETH (`LIMIT`), `#158` SOL (`MARKET`), `#346` NEAR (`MARKET`). (`#146`/`#147` também exibiram `htfTrend: UNKNOWN` em `2026-12-28T19:35:36Z`.)
  - **Invalidações por `SPOOFING_RISK`:** `#183` HYPE, `#184` HYPE, `#334` NEAR.
  - **Sequência rápida `tocou Stop antes da entrada` (`BREAKOUT_MOMENTUM`):** `#305`–`#307` NEAR (3 em ~5 min: `15:14:24`, `15:15:01`, `15:15:09`), além de `#198, #215, #217, #219, #301, #304, #308, #310, #312, #338`.
  - **Expiradas com score alto (`45m`):** `#180` SOL (62), `#192` HYPE (57), `#196` SOL (57), `#144` HYPE (54), `#118` SOL (54), `#170` SOL (52), `#264` SOL (48), `#268` SOL (47), `#117` HYPE (45), `#266` BTC (43), `#284` ETH (41).
  - **Renovações (`REPLACED`) que levaram a setups ativos/vencedores:** `#348`/`#349` NEAR → `#351` (`+$0,15`); `#359` NEAR → `#360` (`OPEN`).

### Validação de Invariantes e Causas Raiz Verificadas em Código
- **`M15` — Correção OCO único colapsado no TP1 (`#331 NEAR`):** **CONFIRMADA AO VIVO** — `#331` (`TP1 2,537`, `MFE +2,95%`) fechou corretamente como **`TP1_TRAILING` (`tp1Hit=true`, `+$0,26`)**, primeiro acerto de TP1 do modo Live.
- **`P19a` — Backfill de taxas via `myTrades` / conversão `BNB`:** **CONFIRMADA AO VIVO** — todos os 8 novos trades fechados e o ativo `#357 HYPE` (`$0,0073`) registraram taxas reais não-zero (`$0,0151`–`$0,0253`), sem nenhum `$0,0000` após `#139`.
- **BUG CRÍTICO VERIFICADO — Falsos `SL_FULL` instantâneos em `#209 HYPE` (`1,12s`, `MAE 0,00%`) e `#238 SOL` (`0,69s`, `MAE -0,05%`):**
  1. `BinanceLiveSessionCoordinator.reconcileNow()` (`BinanceLiveSessionCoordinator.kt:197, 313-368`) é disparado por **dois coletores paralelos** (`BinanceLiveSessionCoordinator:197` e `BinanceLiveMarketCoordinator:54`) sem `Mutex`. Uma chamada atrasada pode sobrescrever `_accountSnapshot.value` com `openOrderLists` antigo/vazio (de antes da criação das OCOs ou afetado por consistência eventual da REST API).
  2. `BinanceLiveExecutionManager.reconcileOpenLiveTrade()` (`BinanceLiveExecutionManager.kt:945-994`) ao ver `tp1Id !in openOrderListIds && tp2Id !in openOrderListIds` **assume imediatamente** que ambas as OCOs executaram — sem consultar o status real da OCO (`GET /api/v3/orderList`), sem checar se o saldo do ativo-base continua na conta e sem janela de graça após `enteredAtMillis`.
  3. Resultado: grava `SL_FULL` falso no preço de stop (`-$0,08` cada), aplica cooldown `LIVE_SL_FULL` de `15m` e **deixa de rastrear a posição/OCO real na Binance** — potencialmente contribuindo para a divergência de saldo (`freeUsdt: $16,29 → $7,26`).
- **Nota menor verificada — `closePrice` abaixo do stop elevado em `#297 BTC` e `#298 NEAR`:** em `BinanceLiveExecutionManager.reconcileOpenLiveTrade()` (linha 1000), `PRE_TP1_PROFIT_LOCK` estima o preço de saída com `lastObservedPrice` em vez de consultar o fill real da ordem executada na Binance (ex.: `#297` SL `48892,38` vs `closePrice 48785,73`; `#298` SL `2,477` vs `closePrice 2,475`).

### Novos Itens de Backlog Diagnosticados (Pós-Relatório #7 — Pendentes)
- [x] **P21 — Corrigir race condition de snapshot stale de `openOrderLists` (`#209 HYPE` / `#238 SOL`):** *(aplicado em 2026-12-30)* `reconcileNow()` serializado com `Mutex` e `syncedAtMillis = requestStartedAt`, coletor duplicado de `executionReports` removido de `BinanceLiveSessionCoordinator.init`, guarda `lastOcoPlacedAtByTradeId` em `BinanceLiveExecutionManager`, e verificação REST real (`GET /api/v3/orderList` + `GET /api/v3/order`) via `queryOrderListStatus` antes de fechar qualquer trade por ausência de OCO (mantendo `OPEN` quando `EXECUTING`/`UNKNOWN`, marcando `SYNC_OCO_FAILED` sem falso `SL_FULL` quando cancelada sem execução, e usando preço/taxa reais de execução inclusive em `PRE_TP1_PROFIT_LOCK`). Coberto por 4 novos testes de regressão em `BinanceLiveExecutionManagerTest`.
- [ ] **P22 — Saldo livre `USDT` (`$7,26`) / rejeições `-2010` (`#145, #146, #147, #158, #346`) e sequência rápida `#305`–`#307`:** conferir na conta Binance Spot os saldos reais de `SOL`, `HYPE`, `NEAR` e histórico de ordens após os falsos `SL_FULL` de `#209`/`#238` (continuação de `P18`). Avaliar cooldown curto após `tocou Stop antes da entrada` em `BREAKOUT_MOMENTUM` no Live (3 tentativas seguidas em ~5 min em `NEAR`). Não afrouxar pisos de entrada enquanto `n < 20` trades limpos e `P21` estiver aberto.

---

## Protocolo para Próximos Relatórios
Ao receber um novo JSON de relatório:
1. Ler este arquivo (`/docs/simbot-calibration-log.md`) antes de responder.
2. Calcular as mesmas quebras: instantâneas (`<1s`) vs atrasadas (`>=1s`), `|score|` no piso vs acima, por moeda, por direção (`LONG`/`SHORT`), por motivo de fechamento, `R:R` realizado (`avgWin / |avgLoss|`), `hadAppPause`, trades devolvidos (`MFE >= 0,90%` que fecharam negativos) e rajadas pós-stop na mesma moeda.
3. Registrar **quais itens do backlog (`M0`, `M1`, ...)** estavam ativos durante a janela do relatório.
4. Adicionar uma nova linha na **Tabela Comparativa** e uma nova seção **Relatório #N** com o delta frente ao relatório anterior.
