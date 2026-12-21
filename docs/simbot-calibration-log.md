# SimBot — Histórico de Relatórios e Calibração

> **Regra obrigatória:** antes de analisar qualquer novo relatório JSON do bot, **leia este arquivo inteiro** para comparar os KPIs, validar o impacto das mudanças aplicadas e registrar o novo relatório ao final deste documento.

---

## Tabela Comparativa entre Relatórios

| # | Período (UTC) | Perfil | Moedas | Candles | Trades Fechados | Win Rate | Net PnL (USD) | Retorno % | Profit Factor | Expectancy | Max DD % | Avg MFE | Avg MAE | Ordens Instant (<1s) | Ordens Atrasadas (>=1s) | `hadAppPause` |
|---|---|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|---|---|
| **#1** | 2026-12-20 15:30 → 2026-12-21 11:05 | `ADVANCED` | BTC, ETH, SOL | Parte `1D+5m` (pré-fix) / `15m` | 21 | 33,33% | -$24,05 | -2,41% | 0,30 | -$1,15 | 2,84% | +0,53% | -0,51% | 14 (50% WR, -$1,92) | 7 (0% WR, -$22,14) | 0 / 32 (false) |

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

## Protocolo para Próximos Relatórios
Ao receber um novo JSON de relatório:
1. Ler este arquivo (`/docs/simbot-calibration-log.md`) antes de responder.
2. Calcular as mesmas quebras: instantâneas (`<1s`) vs atrasadas (`>=1s`), `|score|` no piso vs acima, por moeda, por direção (`LONG`/`SHORT`), por motivo de fechamento, `R:R` realizado (`avgWin / |avgLoss|`), `hadAppPause`, trades devolvidos (`MFE >= 0,90%` que fecharam negativos) e rajadas pós-stop na mesma moeda.
3. Registrar **quais itens do backlog (`M0`, `M1`, ...)** estavam ativos durante a janela do relatório.
4. Adicionar uma nova linha na **Tabela Comparativa** e uma nova seção **Relatório #N** com o delta frente ao relatório anterior.
