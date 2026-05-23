# AgentOps — Autonomous Infrastructure Diagnosis & Repair

An AI-powered system that monitors a running application, detects anomalies, diagnoses root causes using specialized LLM agents, and autonomously repairs issues with confidence-gated human approval.

Built with Java 21, Spring Boot 3.4, and a Next.js real-time dashboard.

---

## Architecture

```
┌──────────────┐     ┌──────────────────────────────────────────────────────┐
│  Target App  │     │                  Orchestrator                        │
│  (Spring     │◄────┤                                                      │
│   Boot +     │     │  ┌──────────┐  ┌───────────┐  ┌──────────┐          │
│   Fault      │     │  │ Monitor  │─►│ Diagnosis │─►│  Repair  │          │
│   Injection) │     │  │  Agent   │  │   Agent   │  │  Agent   │          │
│              │     │  │ (Haiku)  │  │ (Sonnet)  │  │ (Sonnet) │          │
│  /actuator   │     │  └──────────┘  └───────────┘  └──────────┘          │
│  /faults     │     │       │              │              │                │
│  /api/orders │     │       ▼              ▼              ▼                │
└──────────────┘     │  ┌──────────────────────────────────────┐            │
                     │  │        Approval Gate                  │            │
                     │  │  ≥0.85 + LOW  → Auto-execute          │            │
                     │  │  ≥0.70 + !HIGH → Notify + execute     │            │
                     │  │  <0.70 or HIGH → Await human          │            │
                     │  └──────────────────────────────────────┘            │
                     │       │                                              │
                     │       ▼  WebSocket (STOMP)                           │
                     └───────┬──────────────────────────────────────────────┘
                             │
                     ┌───────▼──────────┐
                     │    Dashboard     │
                     │  (Next.js 16)   │
                     │  Live events    │
                     │  Incidents      │
                     │  Approvals      │
                     │  Evaluation     │
                     └─────────────────┘
```

### Agent Pipeline

Each agent follows a **Template Method** pattern (`sense → think → act → reflect`):

1. **MonitorAgent** — Polls metrics every 10s, sends to Claude Haiku for anomaly classification
2. **DiagnosisAgent** — ReAct loop (up to 5 iterations) with tool use: calls `health_check`, `metrics_query`, `log_search` to investigate, then produces a structured diagnosis
3. **RepairAgent** — Proposes concrete fix (CLEAR_FAULT, RESTART_SERVICE, CONFIG_CHANGE, etc.) with confidence + risk assessment
4. **ApprovalGate** — Evaluates confidence × risk to auto-execute, notify, or block for human review

### Multi-Model Routing

| Task Complexity | Model | Use Case |
|----------------|-------|----------|
| TRIAGE | Claude Haiku | Fast anomaly classification |
| ANALYSIS | Claude Sonnet | Diagnosis investigation, repair planning |
| CRITICAL | Claude Opus | Reserved for high-stakes decisions |

All models accessed through **OpenRouter** as a unified gateway.

---

## Project Structure

```
autodiag/
├── pom.xml                       # Parent POM (Spring Boot 3.4, Java 21)
├── docker-compose.yml            # Full stack: target + orchestrator + dashboard + prometheus
├── .env.example                  # API key template
│
├── agentops-common/              # Shared DTOs, enums, events
│   └── model/                    # Incident, RepairProposal, CostRecord, AgentDecision
│
├── agentops-orchestrator/        # The AI brain
│   ├── agent/                    # AgentLoop, MonitorAgent, DiagnosisAgent, RepairAgent
│   ├── routing/                  # ModelRouter, OpenRouterClient (multi-model)
│   ├── tool/                     # AgentTool interface, MetricsQuery, LogSearch, HealthCheck
│   ├── approval/                 # ApprovalGate, RepairExecutor, ApprovalController
│   ├── evaluation/               # EvaluationFramework, EvalScenario, EvalResult
│   └── websocket/                # DashboardEventPublisher (STOMP)
│
├── agentops-target-app/          # The "breakable" microservice
│   ├── controller/               # OrderController, FaultController
│   └── fault/                    # FaultInjector (latency, memory leak, etc.)
│
├── agentops-dashboard/           # Real-time UI
│   └── src/app/                  # Live Feed, Incidents, Approvals, Evaluation pages
│
└── prometheus/                   # Prometheus scrape config
```

---

## Quick Start

### Prerequisites

- Java 21+
- Node.js 20+
- Maven 3.9+ (wrapper included)
- Docker & Docker Compose (optional, for containerized setup)

### Option 1: Local Development

```bash
# 1. Clone and configure
git clone <repo-url> && cd autodiag
cp .env.example .env
# Edit .env → add your OpenRouter API key (get one at https://openrouter.ai)

# 2. Build all modules
./mvnw clean package -DskipTests

# 3. Start target app (terminal 1)
java -jar agentops-target-app/target/agentops-target-app-0.1.0-SNAPSHOT.jar

# 4. Start orchestrator (terminal 2)
export OPENROUTER_API_KEY=sk-or-v1-your-key
java -jar agentops-orchestrator/target/agentops-orchestrator-0.1.0-SNAPSHOT.jar

# 5. Start dashboard (terminal 3)
cd agentops-dashboard && npm install && npm run dev
```

Open http://localhost:3000 to see the dashboard.

### Option 2: Docker Compose

```bash
cp .env.example .env
# Edit .env with your OpenRouter API key
docker compose up --build
```

Services start at: Dashboard `:3000` | Orchestrator `:8080` | Target App `:8081` | Prometheus `:9090`

> **No API key?** The system runs in mock mode with synthetic responses — detection and diagnosis still work for demos.

---

## Demo Walkthrough (~3 minutes)

1. **Open the dashboard** at http://localhost:3000 — you'll see the Live Feed with a green "Connected" indicator
2. **Inject a fault** — click "Inject Latency Spike" on the dashboard (or `POST http://localhost:8081/faults/inject?type=LATENCY_SPIKE&latencyMs=3000`)
3. **Watch the pipeline** — within 10 seconds:
   - MonitorAgent detects the anomaly (confidence ~0.92)
   - DiagnosisAgent investigates using tools (health check, metrics query)
   - RepairAgent proposes CLEAR_FAULT repair
   - ApprovalGate evaluates: high confidence + low risk → auto-executes or notifies
4. **Check the Incidents page** — see the full incident lifecycle with agent reasoning traces
5. **Check the Approvals page** — if the repair needs human approval, approve or reject it here
6. **Run evaluation** — go to the Evaluation page and run scenarios to see accuracy scoring
7. **Clear the fault** — click "Clear Faults" to return to normal

---

## Evaluation Framework

The built-in evaluation framework scores agent performance across three dimensions:

| Phase | Weight | Metric |
|-------|--------|--------|
| Detection | 30% | Correct fault type identified |
| Diagnosis | 50% | Root cause contains expected keywords |
| Repair | 20% | Correct repair action proposed |

### Running Evaluations

```bash
# Run all scenarios
curl -X POST http://localhost:8080/api/eval/run

# Run a specific scenario
curl -X POST http://localhost:8080/api/eval/run/latency-spike-basic

# List available scenarios
curl http://localhost:8080/api/eval/scenarios
```

### Current Scenarios

| Scenario | Fault Type | Expected Repair | Target Score |
|----------|-----------|----------------|--------------|
| `latency-spike-basic` | LATENCY_SPIKE | CLEAR_FAULT | 100% |
| `memory-leak-basic` | MEMORY_LEAK | CLEAR_FAULT | 100% |

---

## Key Design Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Agent pattern | Template Method (sense/think/act/reflect) | Imperative, debuggable, portfolio-readable |
| Tool use | ReAct loop in Java | Core differentiator — not just prompt-and-response |
| LLM routing | Rule-based tiers via OpenRouter | Shows production thinking about cost/latency tradeoffs |
| Human approval | Confidence × risk gating | Realistic deployment pattern for autonomous systems |
| Communication | Spring ApplicationEvents + state machine | No external broker needed; explicit, testable transitions |
| Frontend | STOMP WebSocket over SockJS | Real-time agent traces without polling |

---

## API Reference

### Target App
| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/orders` | GET/POST | Order CRUD |
| `/faults/inject` | POST | Inject fault (`type`, `latencyMs`, `memorySizeKb`) |
| `/faults/clear` | DELETE | Clear all active faults |
| `/faults/active` | GET | List active faults |
| `/actuator/health` | GET | Health check |
| `/actuator/prometheus` | GET | Prometheus metrics |

### Orchestrator
| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/incidents` | GET | List all incidents |
| `/api/incidents/{id}` | GET | Get incident detail |
| `/api/approvals` | GET | List pending approvals |
| `/api/approvals/{id}/approve` | POST | Approve a repair |
| `/api/approvals/{id}/reject` | POST | Reject a repair |
| `/api/eval/scenarios` | GET | List eval scenarios |
| `/api/eval/run` | POST | Run all scenarios |
| `/api/eval/run/{name}` | POST | Run specific scenario |
| `/api/monitor/trigger` | POST | Trigger immediate check |

---

## Testing

```bash
# Run all unit tests (42 tests)
./mvnw test

# Run specific test class
./mvnw test -pl agentops-orchestrator -Dtest=ApprovalGateTest

# Test coverage includes:
# - ApprovalGate threshold logic (12 tests)
# - EvalResult scoring weights (9 tests)
# - AgentContext cost aggregation (5 tests)
# - DiagnosisAgent JSON parsing & tool calls (7 tests)
# - OpenRouterClient mock responses (9 tests)
```

---

## Tech Stack

**Backend:** Java 21, Spring Boot 3.4, Maven multi-module  
**AI/LLM:** OpenRouter (Claude Haiku/Sonnet/Opus, GPT-4o)  
**Observability:** Micrometer, Prometheus, OpenTelemetry  
**Frontend:** Next.js 16, React 19, Tailwind CSS, STOMP/SockJS  
**Infrastructure:** Docker Compose, H2 in-memory DB  

---

## Cost Tracking

Every LLM call is tracked with per-model pricing:

| Model | Input ($/1M tokens) | Output ($/1M tokens) |
|-------|---------------------|----------------------|
| Claude Haiku | $0.25 | $1.25 |
| Claude Sonnet | $3.00 | $15.00 |
| Claude Opus | $15.00 | $75.00 |

Cost is aggregated per-incident and visible in the evaluation results.

---

## License

MIT
