# SimBot — Dicionário de Termos Técnicos

Guia de referência rápida em português para todos os termos técnicos usados nos relatórios, alertas, regras e calibrações do SimBot.

---

## 1. Regimes de Mercado (`marketRegime`)
- **`SQUEEZE_BREAKOUT` (compressão com rompimento):** quando o preço passa um tempo "espremido" em uma faixa muito estreita (baixa volatilidade, como uma mola comprimida) e rompe com força para cima ou para baixo — costuma gerar movimentos rápidos e direcionais.
- **`TRENDING_UP` / `TRENDING_DOWN` (em tendência):** mercado andando claramente em uma direção (alta ou baixa) com força consistente nas médias móveis e no fluxo.
- **`RANGING` (lateralizado):** mercado andando de lado, oscilando entre um teto (resistência) e um piso (suporte) sem tendência definida.
- **Macrotendência `1h` (`HTF` / `higherTimeframeTrend`):** direção maior calculada a partir das velas de 1 hora (`BULLISH` = alta, `BEARISH` = baixa, `NEUTRAL` = neutra), usada para reduzir ruído contra a maré principal. A penalidade de `-25%` contra-tendência é aplicada uma única vez no cálculo da confluência (sem acréscimo extra de `+15` no motor); apenas o perfil `CONSERVATIVE` bloqueia entradas contra-tendência.
- **Keltner Channel (`KC`) & TTM Squeeze:** o Canal de Keltner (`EMA 20`, `ATR 10`, `1,5×`) mede volatilidade real por amplitude das velas (`High`/`Low`). Quando as Bandas de Bollinger entram totalmente dentro do Canal de Keltner (em séries com `High`/`Low` reais), caracteriza compressão **TTM Squeeze** (`SQUEEZE_BREAKOUT`). Quebras duplas fora de Bollinger e Keltner ao mesmo tempo com `RSI >= 68` / `<= 32` geram alerta de exaustão (`OVEREXTENDED_*`).
- **Golden Zone de Fibonacci (`0,382–0,618`):** região clássica de retração usada **apenas como reforço de confluência** (nunca como sinal isolado): oferece bônus no ranqueamento de âncoras de *pullback* (`±0,10%` de tolerância) e reforço modesto de `±5` pontos no score quando já há convicção direcional (`|score| >= 12`) em tendência alinhada.

---

## 2. Tipos de Entrada e Preço (`setupStyle`)
- **Spot (preço atual):** o preço em tempo real da moeda naquele exato segundo.
- **`CONSERVATIVE_PULLBACK` (Pullback / ordem limite):** esperar o preço dar uma pequena "respirada" (recuar um pouco contra a tendência) para entrar num ponto mais favorável — mais barato no `LONG` (`preço <= gatilho`) ou mais caro no `SHORT` (`preço >= gatilho`).
- **`BREAKOUT_MOMENTUM` (Rompimento / ordem stop-entry):** esperar o preço romper de verdade uma barreira estrutural — romper para cima no `LONG` (`preço >= gatilho`) ou para baixo no `SHORT` (`preço <= gatilho`).
- **`MARKET_MOMENTUM` (Ordem a mercado disciplinada):** entrar imediatamente no preço spot atual quando o momento é altamente propício (tendência limpa, a favor do `1h`, score forte, sem conflitos, sem alertas de exaustão e com stop `>= 0,80%` + `R:R líquido` válidos no preço atual).

---

## 3. Métricas de Desempenho e Relatório
- **Win Rate (Taxa de acerto):** percentual de trades fechados que terminaram com lucro líquido positivo.
- **MFE (Máxima Excursão Favorável):** o maior lucro percentual que o trade chegou a atingir enquanto estava aberto.
- **MAE (Máxima Excursão Adversa):** a maior queda percentual que o trade chegou a suportar contra você antes de fechar.
- **R:R bruto vs R:R líquido (Risco/Retorno):**
  - **Bruto:** distância até o alvo (`TP1`) dividida pela distância até o stop (`SL`), sem descontar taxas. No SimBot, o R:R bruto é exibido apenas para referência visual e piso de recalibração de alvo — **não** bloqueia mais ordens em duplicidade.
  - **Líquido (pós-taxas):** o mesmo cálculo descontando taxa de entrada + saída + fricção (*spread*/*slippage*). É o **único critério de R:R** usado pelo `SimBotEngine` para aprovar a execução (`1,25` Conservador / `1,15` Moderado / `1,10` Avançado). Ex.: `R:R líquido 1,10` significa ganhar `$1,10` livres para cada `$1,00` arriscado.
- **Profit Factor (Fator de Lucro):** soma de todos os ganhos dividida pela soma de todas as perdas. Acima de `1,00` significa operação lucrativa; abaixo de `1,00`, negativa.
- **Expectancy (Expectativa matemática):** resultado médio em dólar por trade fechado (`Net PnL / totalClosedTrades`).
- **Max Drawdown (%):** a maior queda percentual registrada do pico ao fundo da curva de capital durante a sessão.
- **Notional (valor nocional / exposição):** valor total da posição aberta em dólares (ex.: comprar `$500` de BTC com saldo de `$1.000` = exposição de `50%`).

---

## 4. Confluência, Proteções e Calibração
- **Score de confluência (`-100` a `+100`):** pontuação que combina indicadores técnicos (`15m` + macro `1h`), livro de ofertas (Order Book) e fluxo de ordens executadas. Positivo indica viés de compra (`LONG`); negativo, venda (`SHORT`).
- **Conflito entre pilares (`hasConflict`):** quando os indicadores discordam fortemente entre si (ex.: gráfico aponta alta, mas o livro de ofertas/fluxo mostra pressão vendedora).
- **Histerese (folga na revalidação):** pequena margem de tolerância (ex.: `5` pontos no score em fills atrasados) para evitar cancelar uma ordem válida só porque o indicador oscilou alguns pontos durante um recuo normal.
- **Break-Even (`BE`):** mover o Stop Loss para o preço de entrada + margem de taxas (`+0,30%` no sentido favorável) para garantir que um trade que já andou a favor não feche negativo.
- **Trailing Stop:** stop móvel que acompanha o preço conforme o lucro cresce, travando ganhos progressivamente.
- **Cooldown:** tempo mínimo de espera antes de abrir nova ordem na mesma moeda (maior após `SL_FULL` para evitar sequências de stops em ruído — *whipsaw*).

---

## 5. Alertas Inteligentes (`smartAlerts`)
- **`OVEREXTENDED_BUY` / `OVEREXTENDED_SELL` (esticado):** preço já subiu ou caiu demais em pouco tempo — risco alto de correção imediata (evita comprar topo ou vender fundo).
- **`SPOOFING_RISK`:** suspeita de paredes/ordens falsas no livro de ofertas tentando induzir o mercado em uma direção.
- **`SHORT_TRAP_RISK`:** risco de "armadilha de vendidos" (preço cai pouco para atrair vendas e depois sobe forte liquidando vendidos).
- **`BUY_ABSORPTION` / `SELL_ABSORPTION`:** grande volume sendo absorvido por compradores ou vendedores em uma faixa específica, sinalizando defesa forte daquele nível.

---

## 6. Status e Motivos de Encerramento
- **`ARMED`:** ordem aberta/armada no livro aguardando o preço atingir o gatilho de entrada; já reserva sua própria margem (`notional + taxa estimada`) do caixa livre e devolve automaticamente se expirar ou for cancelada.
- **`OPEN`:** posição aberta em andamento com Stop Loss e alvos (`TP1`/`TP2`) ativos.
- **`PARTIAL_TP1`:** primeiro alvo (`TP1`) já foi atingido (parcial de `60%`–`65%` realizada) e o restante segue protegido no Break-Even/Trailing rumo ao `TP2`.
- **`TP2`:** posição encerrada com sucesso no segundo alvo.
- **`TP1_TRAILING` / `TP1_BE`:** realizou lucro parcial no `TP1` e fechou o restante no Trailing Stop ou no Break-Even positivo.
- **`DEFENSIVE_BE`:** trade ainda não atingiu `TP1`, mas chegou a andar bem a favor (`>= +0,80%` de MFE) e foi protegido no Break-Even defensivo (com margem para taxas e fricção).
- **`PRE_TP1_PROFIT_LOCK`:** trava de lucro móvel ativada antes do `TP1` (a partir de `MFE >= +1,15%` ou stop elevado acima do ponto de entrada) para garantir encerramento positivo sem devolver o movimento.
- **`SL_FULL`:** posição encerrada no Stop Loss inicial.
- **`EXPIRED`:** ordem armada expirou sem o preço atingir o ponto de entrada dentro do prazo do perfil.
- **`SIGNAL_INVALIDATED`:** ordem armada foi cancelada antes de executar porque o sinal virou, enfraqueceu além da histerese, o stop foi violado ou o R:R líquido ficou abaixo do mínimo.
- **`REPLACED`:** ordem armada substituída por uma nova entrada mais próxima/atualizada ou promovida a mercado.
- **`EMERGENCY_CLOSE`:** liquidação de emergência a mercado (`reduce-only`) de uma posição já aberta para zerar risco imediatamente.

---

## 7. Conformidade com Exchanges Reais (API e Microestrutura)
- **`tickSize` (degrau de preço):** menor variação de preço aceita pela corretora em um par (ex.: `$0,01` no BTC). Ordens com preço fora desse múltiplo são rejeitadas pela API.
- **`stepSize` (degrau de quantidade):** menor fração de quantidade aceita pela corretora (ex.: `0,00001` BTC). O bot arredonda sempre para baixo para nunca exceder o saldo disponível.
- **`minNotional` (valor mínimo da ordem):** valor mínimo em dólar exigido pela corretora para aceitar uma ordem (normalmente `$10`).
- **`Dust` (poeira / fração residual):** restinho de moeda abaixo do `minNotional` que a corretora não permite vender sozinho. A proteção anti-dust fecha 100% no `TP1` caso o restante do `TP2` ficasse pequeno demais.
- **Spread (diferença *bid/ask*):** diferença entre o melhor preço de compra (*bid*) e o melhor preço de venda (*ask*) no livro de ofertas.
- **Slippage (derrapagem):** diferença entre o preço esperado e o preço real em que uma ordem a mercado ou Stop Loss é executada em momentos rápidos.
- **Taxa *Maker* vs. *Taker*:**
  - ***Maker* (`0,08%`):** ordem limite que entra no livro aguardando ser atingida (ex.: entrada em *pullback*, `TP1` e `TP2`) — costuma ter taxa menor.
  - ***Taker* (`0,10%`):** ordem que consome liquidez imediatamente (ex.: `MARKET_MOMENTUM`, rompimento *stop-entry*, Stop Loss) — paga taxa cheia + spread/slippage.
- **`reduce-only` (somente redução):** flag enviada nas ordens de Stop Loss e Alvos na corretora garantindo que elas só podem fechar a posição atual, nunca abrir uma posição contrária por acidente.
- **`clientOrderId` / Idempotência:** identificador único gerado pelo bot para cada ordem. Se a internet falhar e o envio for repetido, a corretora reconhece o código e não abre a posição duas vezes.
- **Kill-Switch Diário (`DAILY_LOSS_LIMIT`):** trava automática de perda máxima no dia UTC (`2%` Conservador, `3,5%` Moderado, `6%` Avançado) que pausa o bot e impede retomada automática até revisão manual.
- **`SPOT_ONLY` vs. `FUTURES_ISOLATED`:** no modo **Spot** (à vista) o bot bloqueia operações de `SHORT` (`SHORT_NOT_SUPPORTED_ON_SPOT`); no modo **Futuros Isolados** permite `LONG` e `SHORT` com margem isolada por posição.
- **Funding Rate (taxa de financiamento):** cobrança/crédito periódico típico de contratos futuros perpétuos (geralmente a cada 8 horas) para manter o preço do contrato próximo ao preço à vista.
- **Reserva de Margem de Ordem (*Order Margin Hold*):** bloqueio imediato do saldo correspondente ao valor da ordem + taxa estimada assim que uma ordem aberta (`ARMED`) é criada. Impede que o mesmo caixa livre seja compartilhado entre várias ordens pendentes ao mesmo tempo — exatamente como ocorre em corretoras reais — e libera o valor imediatamente em caso de cancelamento, expiração ou renovação.
- **OCO único colapsado (`TP1`):** quando uma posição real na Binance é pequena demais para dividir entre `TP1` e `TP2` respeitando o `minNotional`, o bot envia uma única ordem OCO no alvo `TP1`. Ao encerrar com lucro nesse alvo, o trade é contabilizado como `TP1_TRAILING` (`tp1Hit = true`), nunca como `SL_FULL` nem aplicando cooldown de stop.
- **`OCO_FAILED` / `SYNC_OCO_FAILED`:** ocorre quando a corretora rejeita as ordens OCO de proteção após uma entrada ao vivo. O bot tenta uma venda de emergência a mercado; se essa venda também for rejeitada ou não preencher, o trade permanece **aberto** (nunca zerado erroneamente), gera alerta urgente e pausa o bot para revisão manual.
