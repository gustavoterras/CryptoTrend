<div align="center">

<img src="app/src/main/res/drawable/crypto_trend_icon_1795270968907.jpg" alt="CryptoTrend Logo" width="108" style="border-radius: 24px;" />

# CryptoTrend

### Plataforma Android de Inteligência Cripto, Análise On-Chain, Portfólio e IA

[![Android](https://img.shields.io/badge/Android-API%2026%2B-0D8756?logo=android&logoColor=white&style=for-the-badge)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.0-7F52FF?logo=kotlin&logoColor=white&style=for-the-badge)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-1ED788?logo=jetpackcompose&logoColor=12161A&style=for-the-badge)](https://developer.android.com/jetpack/compose)
[![Hilt](https://img.shields.io/badge/DI-Dagger%20Hilt-232A32?style=for-the-badge)](https://dagger.dev/hilt/)
[![Ktor](https://img.shields.io/badge/Network-Ktor%203-087CFA?logo=ktor&logoColor=white&style=for-the-badge)](https://ktor.io/)
[![Firebase AI Logic](https://img.shields.io/badge/AI-Firebase%20AI%20Logic-F59E0B?logo=firebase&logoColor=white&style=for-the-badge)](https://firebase.google.com/)

[![codecov](https://codecov.io/gh/gustavoterras/CryptoTrend/graph/badge.svg?token=2TKVWMR3ZB)](https://codecov.io/gh/gustavoterras/CryptoTrend)
![GitHub Actions Workflow Status](https://img.shields.io/github/actions/workflow/status/gustavoterras/CryptoTrend/android.yml)

*Cotações em tempo real, ativos tokenizados (RWA), Livro de Ordens ao vivo, zonas de liquidez, radar de baleias on-chain, placar de confluência, analista com IA exportável em PDF, alertas automáticos em segundo plano e gestão completa de portfólio com importação via QR Code.*

[Visão Geral](#-visão-geral) •
[Galeria de Telas](#-galeria-de-telas) •
[Funcionalidades Detalhadas](#-funcionalidades-detalhadas) •
[Identidade Visual](#-identidade-visual--design-system) •
[Arquitetura Modular](#-arquitetura-modular) •
[Fontes de Dados & Stack](#-stack-técnica--fontes-de-dados) •
[Segurança & Privacidade](#-segurança--privacidade) •
[Como Executar](#-como-executar)

</div>

---

## 🎯 Visão Geral

O **CryptoTrend** é um aplicativo Android nativo construído em **Kotlin + Jetpack Compose (Material 3)** com arquitetura multimódulo limpa, projetado para unificar em uma única experiência rápida e legível tudo o que investidores e traders precisam para tomar decisões informadas no mercado cripto:

- **Monitoramento em tempo real** com preços animados em estilo odômetro, indicadores globais de mercado (*Fear & Greed*, *Altcoin Season*, *Market Cap* e *Volume 24h*) e suporte nativo à moeda do dispositivo (**BRL** e **USD**).
- **Análise técnica e de microestrutura de mercado** com gráficos interativos (*Live*, candlesticks e linhas), indicadores sobrepostos (*MA, EMA, BOLL, VWAP, VOL, RSI*), **Livro de Ordens (Order Book) ao vivo**, **Liquidez por Zona de Preço** (*Whale Walls*) e **Placar de Confluência** multi-pilar.
- **Inteligência On-Chain nativa** conectada diretamente a redes **Bitcoin (Mempool)**, **EVM (Blockscout)** e **Solana (RPC)** para monitorar fluxos de exchanges, movimentações de baleias e importar saldos de carteiras públicas com privacidade.
- **Inteligência Artificial integrada via Firebase AI Logic** para gerar análises estruturadas de gráficos e de portfólio, responder perguntas de acompanhamento (*follow-up Q&A*) e exportar relatórios em **PDF** ou texto.
- **Alertas automáticos em segundo plano** via `WorkManager` tanto para **Preço Alvo** quanto para **Pontuação de Confluência**, além de **Feed de Notícias Cripto** com leitor seguro na WebView e compartilhamento rápido.

---

## 📱 Galeria de Telas

### Mercado, Gráficos Ao Vivo & Análise Profunda

<table>
  <tr>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_1_58bf51a1.png" alt="Mercado ao Vivo e Indicadores Globais" width="240" /><br/>
      <sub><b>1. Mercado ao Vivo</b><br/>Fear &amp; Greed, Altcoin Season, Market Cap, abas Crypto/Trendings/RWA e sparklines</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_2_932f9021.png" alt="Detalhe do Ativo e Gráfico Ao Vivo" width="240" /><br/>
      <sub><b>2. Gráfico Ao Vivo (BTC)</b><br/>Preço odômetro em tempo real, indicadores MA/EMA/BOLL/VWAP/VOL/RSI, IA e notícias</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_3_0c6a2baf.png" alt="Placar de Confluência, Sentimento e Fluxo de Exchanges" width="240" /><br/>
      <sub><b>3. Confluência &amp; Fluxo</b><br/>Confluence Signal (Short-Term/Swing), Performance por período, Sentimento e Exchange Flow</sub>
    </td>
  </tr>
</table>

### Order Book, Liquidez, Radar de Baleias & Importação On-Chain

<table>
  <tr>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_4_51f40616.png" alt="Livro de Ordens e Liquidez por Zona de Preço" width="240" /><br/>
      <sub><b>4. Order Book &amp; Liquidez</b><br/>Bids/Asks em tempo real com multiplicadores e barreiras de suporte/resistência (Whale Walls)</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_5_6e0c059a.png" alt="Transações de Baleias e Carteiras Monitoradas" width="240" /><br/>
      <sub><b>5. Radar de Baleias</b><br/>Transações Whale → Whale com link para explorador e monitoramento de carteiras de exchanges</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_6_e1855eb2.png" alt="Importação de Carteira On-Chain" width="240" /><br/>
      <sub><b>6. Importar Carteira On-Chain</b><br/>Leitura via QR Code ou endereço público (EVM, BTC, SOL) com descarte imediato do endereço</sub>
    </td>
  </tr>
</table>

### Portfólio Completo: Alocação, Evolução Patrimonial & Histórico

<table>
  <tr>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_7_07a03530.png" alt="Portfólio — Alocação e Ativos" width="240" /><br/>
      <sub><b>7. Portfólio — Ativos</b><br/>Saldo total, P&amp;L, alocação em rosca, preço médio, modo privacidade e Analista de IA</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_8_b8032c9d.png" alt="Portfólio — Evolução Patrimonial" width="240" /><br/>
      <sub><b>8. Portfólio — Evolução</b><br/>Curva Equity vs Invested (1D a All) e ranking de Top Gainers / Top Losers no período</sub>
    </td>
    <td align="center" width="33%">
      <img src="public/assets/aistudio/screenshot_9_5dca14f2.png" alt="Portfólio — Histórico de Operações" width="240" /><br/>
      <sub><b>9. Portfólio — Histórico</b><br/>Log completo de compras, vendas e transferências com edição e exclusão rápida</sub>
    </td>
  </tr>
</table>

---

## ✨ Funcionalidades Detalhadas

### 1. Painel de Mercado, Favoritos, Tendências & RWA
- **Painel Macro em Tempo Real:** cabeçalho compacto com **Fear & Greed Index** (gauge visual), **Altcoin Season Index** (`0–100`), **Capitalização Global de Mercado** (com variação 24h) e **Volume Global 24h**.
- **Abas Segmentadas:** navegação fluida entre **Favoritos**, **Cripto**, **Tendências** e **RWA (Real World Assets)** — cobrindo ativos tokenizados de **Ações**, **Commodities** (como Ouro) e **ETFs**, com filtros por categoria e detalhes de emissores/tokens on-chain.
- **Ordenação Multi-Critério & Sparklines:** ordenação instantânea por **Nome**, **Volume**, **Gráfico** ou **Variação 24h** (crescente/decrescente), com mini gráficos de tendência em cada linha.
- **Busca Unificada:** pesquisa local instantânea combinada com busca remota via API de criptomoedas e RWA, acionada pelo botão flutuante na base.
- **Conversão Automática pela Moeda do Dispositivo:** todo o aplicativo — incluindo mercado, gráficos, Order Book, liquidez, transações de baleias e portfólio — adapta-se automaticamente ao locale/moeda ativa do dispositivo (**BRL** em português / **USD** em inglês).
- **Barra de Navegação Flutuante Inteligente:** barra inferior em pílula com 3 pilares (**Mercado**, **Portfólio**, **Notícias**) que recolhe suavemente durante a rolagem para maximizar o espaço de leitura.

---

### 2. Detalhe do Ativo & Gráfico Técnico Interativo
- **Preço Ao Vivo Estilo Odômetro (`OdometerText`):** atualização contínua via **Coinbase WebSocket** com indicador visual `Live` e carimbo de hora exato, acompanhado de **Vol 24h**, **Máxima 24h** e **Mínima 24h**.
- **Modos de Gráfico & Períodos:** alternância entre gráfico de **Linhas** e **Barras/Candlesticks** (com callout detalhado de Abertura, Máximo, Mínimo, Fechamento e Variação), nos horizontes `Live`, `15m`, `1h`, `4h`, `1d` e períodos estendidos (`7d`, `30d`, `90d`, `1y`).
- **Indicadores Técnicos Configuráveis:** ativação independente de **MA**, **EMA**, **BOLL (Bandas de Bollinger)**, **VWAP**, **VOL (Volume)** e **RSI**, com modal dedicado para ajustar parâmetros de cada indicador.
- **Operações da Carteira no Gráfico:** marcadores visuais de **Entrada (▲)** e **Saída (▼)** plotados diretamente sobre o gráfico, além de um card resumo da sua posição naquele ativo (quantidade, preço médio, P&L realizado e total).
- **Abas Complementares:**
  - **Notícias:** *Market Insights* e carrossel horizontal de notícias relacionadas ao ativo.
  - **Mercado (Onde Negociar):** listagem de corretoras/pares com volume, spread e link externo sanitizado.
  - **Sobre:** estatísticas fundamentais completas (*Market Cap, FDV, TVL, Oferta Circulante/Total/Máxima, ATH/ATL e distâncias, data de gênese, algoritmo de hash, tempo de bloco*), categorias, **Redes & Contratos** (com cópia em um toque) e links oficiais.

---

### 3. Aba Análise: Confluência, Order Book, Liquidez & Radar de Baleias
- **Placar de Confluência (`Confluence Signal`):** motor proprietário que sintetiza múltiplos pilares de mercado em uma pontuação unificada de **`-100` (Venda) a `+100` (Compra)** com percentual de **concordância entre pilares** e alternância entre horizonte **Curto Prazo (*Short-Term*)** e **Swing**, além de atalho direto para criar alertas baseados nessa pontuação.
- **Performance por Período:** visão comparativa rápida de retorno em `1D`, `7D`, `14D`, `30D`, `60D`, `200D` e `1Y`.
- **Termômetro da Comunidade (*Community Sentiment*):** proporção *Bullish* vs *Bearish* e contagem de usuários acompanhando o ativo.
- **Fluxo de Exchanges (*Exchange Flow*):** análise on-chain de **Saques (Withdrawals)** vs **Depósitos (Deposits)**, **Fluxo Líquido (*Net Flow*)** e monitoramento de transferências **Wallet-to-Wallet (OTC / custódia)**, com ajuda contextual interativa (`?`) em cada bloco.
- **Livro de Ordens Ao Vivo (`Order Book`):** visualização em tempo real de **Bids (Compras)** e **Asks (Vendas)** com cálculo de spread, barras de profundidade proporcionais e **multiplicadores de agrupamento de preço** configuráveis (incluindo escalas de `$100` e `$1000`, com pré-seleção inteligente do nível intermediário).
- **Liquidez por Zona de Preço (`Liquidity by Price Zone`):** agregação acumulada das barreiras de **Suporte de Compra** vs **Resistência de Venda** acima e abaixo do preço atual, destacando automaticamente **Whale Walls** com atualização periódica configurável (ex: `15s`).
- **Radar de Baleias (`Transactions` & `Wallets`):**
  - Feed em tempo real de grandes transações on-chain (`Whale → Whale`, entradas e saídas de exchanges) com valor convertido na moeda do dispositivo, quantidade nativa, endereços abreviados, tempo relativo e link direto para o explorador da blockchain.
  - Monitoramento de carteiras conhecidas de exchanges (*Binance Cold Wallet*, *Bitfinex Cold Wallet*, etc.) e suporte para **adicionar carteiras personalizadas** (`+ Add wallet`) na watchlist local.

---

### 4. Analista de Inteligência Artificial (Gráfico & Portfólio)
- **Análise Sob Demanda via Firebase AI Logic (Gemini):** disponível tanto nos **detalhes de qualquer ativo** (analisando tendência de preço, indicadores técnicos, confluência e contexto) quanto no **Portfólio** (avaliando diversificação, exposição, risco e desempenho).
- **Perguntas de Acompanhamento (*Follow-up Q&A*):** conversa contextual contínua dentro do relatório para aprofundar dúvidas específicas sem perder os dados analisados.
- **Exportação & Compartilhamento Profissional:** menu integrado para **compartilhar como relatório em PDF** (gerado nativamente com `PdfDocument`, layout editorial paginado e `FileProvider`), **compartilhar como texto formatado** ou **copiar para a área de transferência**.
- **Cache Local Inteligente:** armazenamento em Room para evitar reprocessamentos desnecessários e exibir rapidamente análises recentes.

---

### 5. Alertas Inteligentes (Preço Alvo & Confluência)
- **Dois Modos de Alerta:**
  - **Alerta de Preço:** dispara quando a cotação atinge valor **Acima ou igual (≥)** ou **Abaixo ou igual (≤)** ao preço alvo, exibindo a distância percentual em relação ao preço atual.
  - **Alerta de Confluência:** dispara quando a pontuação do indicador (`-100` a `+100`) atinge o limiar definido no horizonte escolhido (*Curto Prazo* ou *Swing*).
- **Frequência Flexível:** escolha entre **Apenas uma vez**, **Uma vez ao dia** (máximo 1x a cada 24h) ou **Sempre** (enquanto permanecer na faixa).
- **Execução em Segundo Plano (`WorkManager`):** verificação periódica automática a cada ~15 minutos com notificações ricas que levam diretamente ao gráfico do ativo ao tocar.
- **Central de Alertas Dedicada:** gerenciamento completo com abas (`Todos`, `Preço`, `Confluência`), busca por nome/símbolo, ativação/pausa por switch, edição, exclusão, limpeza de histórico disparado e estado vazio com animação Lottie personalizada.

---

### 6. Gestão de Portfólio & Importação On-Chain Privada
- **Resumo Patrimonial Completo:** saldo total ao vivo, variação 24h, **P&L total**, **Capital Investido**, **Lucro/Prejuízo Realizado** e **Modo Privacidade** (ícone de olho no topo para ocultar todos os valores sensíveis instantaneamente).
- **Importação On-Chain sem Custódia e com Privacidade:**
  - Escaneie um **QR Code** (Google Play Services Code Scanner) ou cole qualquer endereço público de redes **Bitcoin (BTC)**, **Solana (SOL)** ou **EVM**.
  - O app consulta os saldos verificados diretamente na blockchain, exibe prévia com valor em moeda local, distribuição **L1 / L2 / Stablecoins**, transações recentes e taxas estimadas, importa os ativos em um toque e **descarta o endereço público imediatamente após a leitura**.
- **Registro Manual & Edição Flexível:** suporte a lançamentos de **Compra**, **Venda**, **Transferência de Entrada** e **Transferência de Saída**, com atualizações automáticas de posições, preço médio ponderado (PM) e histórico editável.
- **Visualizações Analíticas:**
  - **Ativos:** gráfico de rosca (*Portfolio Allocation*) e cards detalhados com botão rápido `+` para nova operação.
  - **Evolução:** curva comparativa **Patrimônio (*Equity*) vs Investido** em `1D`, `7D`, `30D`, `90D` e `Tudo`, somada ao ranking de **Top Gainers** e **Top Losers** do período.
  - **Histórico:** linha do tempo cronológica com edição e exclusão protegida por confirmação.
  - **Comparação de Carteiras (`Portfolio Comparison`):** tela dedicada para comparar desempenho e alocação entre carteiras on-chain.

---

### 7. Feed de Notícias Cripto & Leitor Integrado na WebView
- **Agregador Multi-Idioma (RSS):** notícias cripto curadas automaticamente no idioma do dispositivo (**PT** e **EN**) com cache local, *pull-to-refresh* e proteção contra falhas via *circuit breaker*.
- **WebView Segura e Moderna (`WebViewScreen`):**
  - Barra superior Material 3 com botão de voltar, título dinâmico da matéria, domínio limpo e barra linear de progresso de carregamento.
  - Validação estrita de URLs (`WebViewUrlValidator`) bloqueando esquemas inseguros (`javascript:`, `file://`, `content://`, `data:`, `intent://` e HTTP em texto plano), proteção contra mixed content e recuperação automática em caso de crash do renderizador.
  - **Compartilhamento Direto na WebView:** bottom sheet elegante acionado na barra superior com prévia da página e ações para **Enviar link** (chooser do sistema), **Copiar link**, **Copiar título e link** ou **Abrir no navegador externo**.

---

## 🎨 Identidade Visual & Design System

Todo o visual do **CryptoTrend** é centralizado no módulo `:core:dsm` (`DSMTheme`), oferecendo suporte completo a **Dark Mode** e **Light Mode** com tokens semânticos consistentes:

| Token / Papel Visual | Dark Mode | Light Mode | Uso Principal |
| :--- | :---: | :---: | :--- |
| **Brand Splash / Logo** | `#0C7D52` | `#0C7D52` | Fundo institucional do ícone e splash screen |
| **Background (Canvas)** | `#12161A` | `#FFFFFF` | Fundo principal das telas e bottom sheets |
| **Surface Card (`primary`)** | `#1A2026` | `#FFFFFF` | Cards elevados, listas e painéis de métricas |
| **Secondary Surface (`tertiary`)** | `#232A32` | `#F3F5F8` | Chips, campos de entrada e superfícies de apoio |
| **Hairline Border (`outlineVariant`)** | `#222930` | `#ECEFF3` | Divisores sutis e contornos de cards |
| **Primary Text (`surface`)** | `#F8FAFC` | `#111827` | Títulos, valores principais e ícones ativos |
| **Muted Text (`onSurfaceVariant`)** | `#94A3B8` | `#6B7280` | Legendas, rótulos e metadados |
| **Live / Bullish (`scrim`)** | `#1ED788` | `#12A86E` | Alta, bids, badge ao vivo e indicadores positivos |
| **Accent Link (`surfaceTint`)** | `#22D38A` | `#0D8756` | Links, abas ativas e CTAs secundários |
| **Highlight (`inversePrimary`)** | `#FBBF24` | `#F59E0B` | Ponto dourado do logo, favoritos e destaques |
| **Bearish / Alert (`error`)** | `#E04838` | `#E04838` | Quedas, asks, exclusões e alertas de erro |

- **Tipografia:** combinação de **Avenir Next** (títulos e interface editorial limpa) com **Space Grotesk** (`fontFeatureSettings = "tnum"`) para alinhamento tabular impecável em preços, livros de ordens e saldos financeiros.
- **Micro-interações:** animações Lottie em estilo marca d'água adaptadas dinamicamente ao tema (`favorites_empty_avatar.json`, `portfolio_empty_yield.json`, `alerts_empty_bell.json`, `error_avatar_animation.json`), shimmer skeletons e transições com `AnimatedContent`.

---

## 🏗️ Arquitetura Modular

O projeto segue **Clean Architecture + MVVM / MVI unidirecional** com **14 módulos Gradle** altamente desacoplados, injeção de dependência via **Dagger Hilt** e navegação tipada via **Navigation Compose (`@Serializable`)**:

```text
CryptoTrend/
├── app/                      # Shell da aplicação, MainActivity, SplashScreen, NavigationGraph, WorkManager & Firebase AI
├── core/
│   ├── dsm/                  # Design System Material 3, Theme, Typography, WebViewScreen + Share Sheet, AI Report UI/PDF, Lottie
│   ├── common/               # Formatação de moeda/locale (BRL/USD), DataRefreshCoordinator, contratos de IA
│   ├── navigation/           # Rotas type-safe (@Serializable Screen.*)
│   ├── network/              # Cliente Ktor (CIO + WebSockets + ContentNegotiation) e NetworkCircuitBreaker
│   └── database/             # Room Database (Favorites, Portfolio, Price/Confluence Alerts, Whale Watchlist, AI & List Cache)
├── data/
│   ├── coingecko/            # API v3 CoinGecko (mercados, global, gráficos, detalhes, RWA, tickers, busca)
│   ├── coinbase/             # WebSocket & REST Coinbase (preços em tempo real e Order Book / liquidez)
│   ├── onchain/              # Clientes diretos: MempoolBitcoinClient, BlockscoutEvmClient e SolanaRpcClient
│   └── rssfeeds/             # Agregador RSS cripto (fontes PT e EN) com resiliência
└── feature/
    ├── coins/                # Home/Mercado, RWA, Detalhe do Ativo, Gráficos, Análise/Baleias e Central de Alertas
    ├── portfolio/            # Portfólio (Ativos, Evolução, Histórico), Importação QR/On-Chain, Comparação e IA
    ├── favorites/            # Gestão de Favoritos / Watchlist
    ├── feeds/                # Feed de Notícias Cripto
    └── search/               # Busca local + remota de criptomoedas
```

---

## 🛠️ Stack Técnica & Fontes de Dados

### Tecnologias Principais
- **Linguagem & UI:** Kotlin `2.0.0`, Jetpack Compose (BOM `2024.05.00`), Material Design 3, ConstraintLayout Compose, Glide Compose, Lottie Compose (`6.5.2`).
- **Concorrência & Estado:** Kotlin Coroutines, `StateFlow` / `Flow`, `collectAsStateWithLifecycle`, ViewModel.
- **Injeção de Dependência & Compilação:** Dagger Hilt (`2.51.1`) com KSP (`2.0.0-1.0.21`).
- **Rede & Serialização:** Ktor Client `3.0.3` (engine CIO, WebSockets, GZip Encoding, Content Negotiation) + `kotlinx.serialization`.
- **Persistência & Background:** Room `2.6.1`, DataStore Preferences `1.1.1`, WorkManager `2.9.1`.
- **IA & Recursos Nativos:** Firebase AI Logic (Gemini) + Firebase App Check, Google Play Services Code Scanner (QR Code sem permissão invasiva de câmera), AndroidX Core SplashScreen.
- **Testes & Cobertura:** JUnit 4, MockK, Turbine, `kotlinx-coroutines-test`, AndroidX Arch Core Testing e Kover (`0.8.1`).

### Integrações & Provedores de Dados
| Provedor | Finalidade |
| :--- | :--- |
| **CoinGecko API v3** | Cotações, métricas globais, sparklines, gráficos OHLC/históricos, RWA, tickers, metadados e busca |
| **Coinbase WebSocket / API** | Streaming em tempo real de preço (`Live`) e livro de ordens (*Order Book* & *Liquidity Walls*) |
| **Mempool.space API** | Consulta on-chain Bitcoin (saldos, transações de baleias, carteiras monitoradas e taxas) |
| **Blockscout API** | Consulta on-chain para redes EVM (saldos, tokens L1/L2/stablecoins e histórico) |
| **Solana RPC** | Consulta on-chain nativa de saldos e movimentações na rede Solana |
| **RSS Feeds (PT / EN)** | Notícias cripto em tempo real agregadas por idioma do dispositivo |
| **Firebase AI Logic** | Análises geradas por IA (gráfico e portfólio) com chat contextual protegido por App Check |

---

## 🔒 Segurança & Privacidade

- **Privacidade Zero-Retention na Importação de Carteira:** ao importar via QR Code ou endereço público (BTC, EVM ou SOL), apenas saldos públicos são lidos e o endereço é descartado imediatamente após a importação — nenhuma chave privada ou seed phrase é solicitada ou armazenada.
- **Modo Privacidade no Portfólio:** ocultação instantânea de saldos, P&L e valores investidos na interface.
- **WebView Endurecida (`WebViewUrlValidator`):** bloqueio rigoroso de `javascript:`, `file://`, `content://`, `data:`, `intent://` e HTTP sem criptografia, além de `allowFileAccess = false`, `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`, Safe Browsing habilitado e recuperação de crash de processo.
- **Compartilhamento Seguro via `FileProvider`:** exportação de relatórios PDF em diretório isolado de cache (`shared_reports/`) com permissões temporárias de leitura e limpeza automática de arquivos antigos (> 24h).
- **Credenciais Fora do Código:** chaves opcionais de API são gerenciadas via variáveis de ambiente / painel **Secrets** (`.env.example`) e injetadas em tempo de build via `BuildConfig`, nunca versionadas no repositório.

---

## 🚀 Como Executar

### Pré-requisitos
- **Android Studio** (Iguana / Jellyfish ou superior) com **JDK 17**
- **Android SDK 34** (`minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`)

### Configuração Opcional de Chaves (`.env.example`)
O aplicativo funciona imediatamente com os endpoints públicos padrão. Caso deseje utilizar uma chave **CoinGecko** (Demo ou Pro), configure as variáveis no painel **Secrets** do ambiente (ou no ambiente de CI), conforme documentado em `.env.example`:

```dotenv
COINGECKO_API_KEY=sua_chave_opcional
# Opcional — apenas para CoinGecko Pro:
# COINGECKO_BASE_URL=https://pro-api.coingecko.com/api/
```

### Comandos Úteis de Build e Testes

```bash
# Compilar APK de Debug
./gradlew :app:assembleDebug

# Executar todos os testes unitários do projeto
./gradlew testDebugUnitTest

# Executar testes de módulos específicos
./gradlew :feature:coins:testDebugUnitTest :feature:portfolio:testDebugUnitTest :feature:feeds:testDebugUnitTest

# Gerar relatório de cobertura com Kover
./gradlew :app:koverHtmlReportDebug
```

---

## 🌍 Internacionalização (i18n)

O **CryptoTrend** possui suporte completo a **Inglês (`values`)** e **Português (`values-pt`)**, adaptando automaticamente textos da interface, formatação de datas, notícias RSS e moeda de cotação (**USD** / **BRL**) de acordo com o idioma do dispositivo.

---

<div align="center">
  <sub>Construído com Kotlin, Jetpack Compose e Material 3 • <b>CryptoTrend</b></sub>
</div>
