# PlaySpace — Sistema de Reserva de Quadras

PlaySpace é uma aplicação full stack para administrar arenas esportivas e conectar jogadores. O projeto resolve um problema operacional real: concentrar disponibilidade, reservas, agenda, pagamentos demonstrativos, clientes, campeonatos e comunidade em uma única fonte de dados, com experiências distintas para administração e jogador.

**[Testar o PlaySpace no navegador](https://matheus-samuel-projetos.supertarragon256.chatgpt.site/playspace/)** · [Todas as demonstrações](https://matheus-samuel-projetos.supertarragon256.chatgpt.site/)

Confira os horários disponíveis, simule uma reserva e acompanhe a ocupação das quadras. A demonstração usa dados fictícios e funciona no navegador, sem cadastro. Para testar a API e o banco de dados, execute o projeto localmente.

Mais do que um catálogo de telas, o sistema implementa regras de negócio no backend, persistência relacional, autenticação e autorização por perfil, métricas calculadas a partir dos registros persistidos, execução conteinerizada e dados de demonstração coerentes para portfólio.

![Landing page do PlaySpace](docs/screenshots/landing-desktop.webp)

## O que o projeto demonstra

- aplicação SPA responsiva em React e TypeScript, integrada a uma API REST Spring Boot;
- autenticação stateless com JWT e autorização `ADMIN`/`CLIENTE` também no backend;
- reservas com disponibilidade, edição, cancelamento, conflito de horário e preço calculado no servidor;
- dashboards e relatórios derivados de reservas e pagamentos persistidos;
- PostgreSQL versionado com Flyway e compatibilidade controlada com volumes locais anteriores;
- seed de portfólio idempotente e reconciliável, restrito ao profile `demo`;
- tratamento global de erros em português, logs correlacionáveis e validação de entrada;
- testes automatizados, auditoria de dependências, builds de produção e smoke test do Compose no CI;
- atenção a estados de carregamento, erro, vazio, confirmação, tema e diferentes tamanhos de tela.

## Funcionalidades

### Administração

![Dashboard administrativo](docs/screenshots/admin-dashboard-desktop.webp)

- dashboard com reservas do dia e da semana, ocupação, receita aprovada, cancelamentos, jogadores ativos, próximas reservas e atividade recente;
- gráficos dinâmicos por status, modalidade, horário, quadra e evolução temporal, sem categorias esportivas fixas no frontend;
- agenda diária, semanal e mensal, filtros, navegação por período, detalhes e criação por horário;
- gestão de reservas: criar, editar, confirmar, concluir, cancelar e acompanhar histórico;
- gestão de quadras: cadastro, edição, arquivamento lógico, modalidade, capacidade, preço, imagem, iluminação, cobertura e manutenção;
- pagamentos demonstrativos com status, comprovante e estorno administrativo auditado;
- gestão de usuários, papéis, ativação, inativação e redefinição de senha;
- campeonatos com cadastro, edição, status, inscrições, participantes, limite de vagas e histórico;
- comunidade com publicações, comentários, curtidas, compartilhamento e moderação;
- relatórios por período com indicadores e exportação CSV, além de impressão/PDF;
- configurações de empresa, funcionamento, reservas, preços, pagamentos, notificações, aparência e segurança;
- pesquisa global agrupada e central de notificações com leitura individual ou em lote.

### Cliente/Jogador

- consulta de quadras, estrutura, preço e disponibilidade;
- fluxo guiado para criar e pagar uma reserva demonstrativa;
- edição e cancelamento de reservas quando as regras permitem;
- agenda sem exposição dos dados pessoais de outros jogadores;
- histórico de reservas e pagamentos, avaliações e estatísticas da conta;
- feed da comunidade, comentários, curtidas e compartilhamento;
- ranking por período e modalidade;
- busca de parceiros por perfil esportivo, localização, nível e disponibilidade;
- inscrição e cancelamento de inscrição em campeonatos;
- edição de perfil, avatar por URL, preferências e troca de senha;
- notificações relacionadas aos eventos da conta.

## Regras de negócio em destaque

### Reservas e agenda

- datas passadas e períodos fora do funcionamento são rejeitados;
- duração mínima, intervalo dos slots e antecedência seguem as configurações da plataforma;
- quantidade de jogadores respeita a capacidade da quadra;
- quadras inativas ou em manutenção não recebem novas reservas;
- sobreposição é validada no serviço e protegida por lock pessimista da quadra;
- a edição em `PUT /api/reservations/{id}` repete as validações de disponibilidade e autorização;
- o valor é recalculado no servidor conforme quadra e duração;
- transições inválidas, como concluir uma reserva futura ou reativar um horário já ocupado, são bloqueadas;
- a agenda usa início e fim reais da reserva, inclusive em compromissos com mais de um slot.

### Pagamentos

- PIX, crédito e débito são simulações identificadas como demonstrativas;
- métodos desabilitados nas configurações não podem ser usados;
- reservas vencidas ou canceladas não podem receber pagamento;
- somente pagamentos aprovados entram na receita;
- estorno é administrativo, mantém rastreabilidade e atualiza a reserva relacionada quando aplicável.

### Usuários e segurança

- cadastro público sempre cria um `CLIENTE`; privilégio administrativo nunca vem do payload público;
- controles de acesso são aplicados nos endpoints, não apenas pela visibilidade de botões;
- um cliente só altera, paga, cancela e avalia recursos autorizados para sua conta;
- senha é armazenada com BCrypt e validada segundo a política configurada;
- autoinativação administrativa e operações que eliminariam o último administrador ativo são protegidas;
- publicações, comentários, inscrições e interesses validam autoria e duplicidade.

### Campeonatos e comunidade

- campeonatos possuem domínio próprio, estados, datas, modalidade, vagas e inscrições persistidas;
- limite de participantes, inscrição duplicada e encerramento do prazo são validados no serviço;
- o fluxo atual usa `/api/championships`; o endpoint visual/fictício de campeonato do domínio legado foi removido;
- curtidas são idempotentes e comentários/publicações respeitam autoria ou moderação administrativa;
- avaliações exigem uma reserva concluída do próprio jogador e são únicas por reserva.

## Dados de demonstração

Os dados a seguir são para a execução local. Para acessar a demonstração pública, use o link no início deste arquivo.

O profile Spring `demo` prepara uma pequena operação esportiva coerente para apresentação. O conjunto de referência contém:

| Domínio | Conteúdo de referência |
| --- | --- |
| Usuários | 20 pessoas, com administradores, clientes, níveis, cidades, modalidades e uma conta inativa |
| Quadras | 8 espaços com preços, capacidades, estruturas e estados diferentes |
| Modalidades | 7 modalidades ativas, incluindo Beach Tennis, Futevôlei, Society, Tênis, Vôlei, Vôlei de Areia e Basquete |
| Reservas | 168 reservas distribuídas entre histórico, semana corrente e futuro, com diferentes durações e status |
| Operação | pagamentos, avaliações, notificações, atividades, publicações, comentários, curtidas e campeonatos relacionados |

Os registros controlados pelo seed usam chaves de negócio estáveis. Novas execuções reconciliam esse conjunto em vez de inserir duplicatas, sem apagar registros criados pelo usuário. Datas são posicionadas em relação ao dia da execução para que dashboard, agenda e relatórios continuem úteis em demonstrações futuras.

O seed existe somente no profile `demo`; não é habilitado por padrão em ambientes reais.

## Arquitetura

```mermaid
flowchart LR
    U["Navegador"] --> F["React + TypeScript + Vite"]
    F -->|"/api"| N["Nginx / proxy do Vite"]
    N --> B["Spring Boot REST API"]
    B --> S["Spring Security + JWT"]
    B --> A["Controllers + DTOs + Services transacionais"]
    A --> J["JPA / Hibernate validate"]
    J --> P[("PostgreSQL")]
    M["Flyway V1–V6"] --> P
    D["Seed reconciliável · profile demo"] --> P
    L["Modo local explícito · VITE_DEMO_MODE=true"] -.-> F
```

O Compose executa o caminho integrado completo: frontend, API e PostgreSQL. O modo local do navegador é uma alternativa deliberada para apresentações sem backend e não participa silenciosamente de uma sessão conectada.

### Stack

| Camada | Tecnologias |
| --- | --- |
| Frontend | React 18, TypeScript 5.7, Vite 6, React Router 7, Tailwind CSS, Recharts e Lucide |
| Backend | Java 21, Spring Boot 3.4, Spring Security, JJWT, Bean Validation e Spring Data JPA |
| Banco | PostgreSQL 16, Flyway e Hibernate com `ddl-auto=validate` |
| Testes | JUnit 5, Spring Boot Test, MockMvc, H2 em modo PostgreSQL, Vitest e Testing Library |
| Infra | Docker, Docker Compose e Nginx |
| Documentação | OpenAPI/Swagger e este guia de execução |
| CI | GitHub Actions com Node 22, Temurin 21 e Docker Compose |

## Perfis e credenciais demo

| Perfil | E-mail | Senha |
| --- | --- | --- |
| Administrador | `admin@playspace.com` | `Admin@123` |
| Cliente/Jogador | `cliente@playspace.com` | `Cliente@123` |

Essas credenciais existem exclusivamente para o profile `demo` e não devem ser reaproveitadas em produção.

## Executar com Docker

Pré-requisito: Docker Desktop ou Docker Engine com Compose v2.

```powershell
Copy-Item .env.example .env
docker compose up -d --build --wait
docker compose ps
```

No macOS/Linux, substitua o primeiro comando por `cp .env.example .env`.

A stack só é considerada pronta quando os healthchecks de PostgreSQL, backend e frontend estão saudáveis. O frontend aguarda a API, e a API aguarda o banco.

| Serviço | Endereço local |
| --- | --- |
| Aplicação | <http://localhost:3002> |
| API | <http://localhost:28080> |
| Swagger UI | <http://localhost:28080/swagger-ui.html> |
| OpenAPI JSON | <http://localhost:28080/v3/api-docs> |

Para acompanhar a inicialização:

```powershell
docker compose logs -f backend
```

Para encerrar preservando o volume:

```powershell
docker compose down
```

`docker compose down -v` apaga o banco local e não é necessário para atualizar o projeto. Use-o somente quando quiser descartar conscientemente todos os dados do volume.

### JWT no Compose

No profile `demo`, `JWT_SECRET` pode ficar vazio. Nesse caso, o backend gera uma chave criptograficamente aleatória de 256 bits a cada inicialização. Isso evita uma chave previsível no repositório, mas invalida sessões após reiniciar a API — comportamento adequado para a demonstração local.

Fora do profile `demo`, a aplicação falha de forma segura se `JWT_SECRET` estiver ausente ou tiver menos de 256 bits. Em produção, forneça o segredo por um gerenciador de segredos, não por arquivo versionado.

### Compatibilidade com volume local anterior

Instalações antigas do demo podem possuir o schema equivalente à V1, criado antes da adoção do Flyway, mas sem a tabela `flyway_schema_history`. No profile `demo`, o PlaySpace:

1. adota esse schema com baseline na versão 1;
2. normaliza apenas nomes conhecidos de constraints legadas do Hibernate;
3. aplica as migrations V2–V6;
4. preserva os dados já existentes.

Essa compatibilidade é limitada ao profile de demonstração. Fora dele, o baseline automático permanece desabilitado e um banco não auditado falha sem assumir sua estrutura. Ainda assim, faça backup antes de migrar qualquer banco importante.

## Execução para desenvolvimento

Pré-requisitos: Java 21, Maven 3.9+, Node.js 22 e PostgreSQL 16.

Backend com o profile demo:

```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE = "demo"
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/playspace"
$env:SPRING_DATASOURCE_USERNAME = "playspace"
$env:SPRING_DATASOURCE_PASSWORD = "playspace"
mvn spring-boot:run
```

Frontend conectado à API:

```powershell
cd frontend
npm ci
npm run dev
```

O Vite inicia em <http://localhost:5173> e usa `/api` como base por padrão.

### Modo local explícito do frontend

O PlaySpace não troca automaticamente para dados locais quando a API falha. A hidratação conectada é atômica: uma falha mantém a sessão fora do sistema e apresenta uma mensagem clara, sem misturar dados reais com coleções demonstrativas.

Para executar intencionalmente o frontend sem backend:

```powershell
cd frontend
$env:VITE_DEMO_MODE = "true"
npm run dev
```

O modo local também é habilitado pelo ambiente `test`. Nele, as alterações demonstrativas ficam no `localStorage`; pagamentos continuam sendo simulações e não há comunicação com PostgreSQL. Não defina `VITE_DEMO_MODE=true` no build conectado do Compose.

## Variáveis principais

| Variável | Finalidade | Compose demo |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Perfis Spring ativos | `demo` |
| `SPRING_DATASOURCE_URL` | Conexão JDBC | PostgreSQL interno do Compose |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | Banco e credenciais locais | `playspace` |
| `JWT_SECRET` | Assinatura HMAC do JWT | vazio gera segredo efêmero somente no demo |
| `JWT_EXPIRATION_MINUTES` | Expiração padrão da sessão | `120` |
| `CORS_ALLOWED_ORIGINS` | Origens aceitas, separadas por vírgula | portas locais do frontend |
| `TZ` | Fuso dos serviços | `America/Sao_Paulo` |
| `BACKEND_HOST_PORT` | Porta exposta da API | `28080` |
| `FRONTEND_HOST_PORT` | Porta exposta do Nginx | `3002` |
| `VITE_API_URL` | Base HTTP usada pelo frontend | `/api` |
| `VITE_DEMO_MODE` | Habilita o modo local do navegador | não definido no Compose |

Antes de qualquer uso público, troque as credenciais do PostgreSQL, desative o profile `demo`, defina um segredo JWT forte e restrinja CORS ao domínio implantado.

## API — endpoints principais

Todos os caminhos usam o prefixo `/api`.

| Domínio | Endpoints representativos |
| --- | --- |
| Autenticação | `POST /auth/login`, `POST /auth/register`, `GET /auth/me` |
| Perfil | `GET/PUT /profile`, `PUT /profile/password`, `GET/PUT /profile/preferences` |
| Quadras | `GET /courts`, `POST /courts`, `PUT /courts/{id}`, `DELETE /courts/{id}` |
| Reservas | `GET /reservations`, `GET /reservations/my`, `GET /reservations/availability`, `POST /reservations`, `PUT /reservations/{id}`, `PUT /reservations/{id}/cancel` |
| Pagamentos | `GET /payments`, `GET /payments/my`, `POST /payments/demo`, `POST /payments/{id}/refund` |
| Comunidade | `/community/posts`, `/community/posts/{id}/likes`, `/community/posts/{id}/comments`, `/community/reviews`, `/community/ranking` |
| Campeonatos | `/championships`, `/championships/{id}/enrollments`, `/championships/{id}/participants` |
| Parceiros | `/partners`, `/partners/profiles/me`, `/partner-interests` |
| Notificações | `GET /notifications`, `PUT /notifications/{id}/read`, `PUT /notifications/read-all` |
| Configuração pública | `GET /settings/public` — somente preferências operacionais e visuais seguras para usuários autenticados |
| Gestão | `/users`, `GET/PUT /settings` (ADMIN), `/dashboard/admin`, `/reports` |
| Relatórios | `GET /reports/export/csv`, `GET /reports/export/pdf` |

O contrato completo pode ser explorado no Swagger com a aplicação em execução.

## Migrations

| Versão | Responsabilidade |
| --- | --- |
| V1 | schema inicial de usuários, quadras, reservas, pagamentos, notificações e domínios operacionais |
| V2 | publicações, comentários, curtidas e restrições das interações da comunidade |
| V3 | perfil, preferências, configurações, campeonatos e busca de parceiros |
| V4 | vínculo e unicidade de avaliações por reserva |
| V5 | data/hora de estorno em pagamentos |
| V6 | catálogo dinâmico de modalidades e migração dos valores esportivos anteriores |

O Hibernate valida o schema; as alterações estruturais pertencem às migrations.

## Qualidade, testes e CI

Os comandos locais que reproduzem os principais gates são:

```powershell
cd frontend
npm ci
npm run test:run
npm run build
npm audit --audit-level=high

cd ..\backend
mvn test
mvn package -DskipTests

cd ..
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

A suíte prioriza autenticação e autorização, regras e conflito de reservas, preço, pagamentos, notificações, erros da API, migrations e reconciliação do seed no backend; no frontend, cobre sessão, disponibilidade, agenda, dados demonstrativos, dashboard, pagamentos, relatórios e fluxos críticos de interface.

O workflow [`.github/workflows/quality.yml`](.github/workflows/quality.yml) executa:

1. instalação reprodutível, auditoria de vulnerabilidades de severidade alta, testes e build do frontend;
2. migrations e testes do backend;
3. validação do modelo Compose, build, inicialização com `--wait` e smoke tests HTTP da aplicação e da API.

As contagens de testes não são fixadas neste documento porque evoluem com o projeto; o resultado vigente é sempre o do workflow e dos comandos acima.

## Estrutura do repositório

```text
.
├── .github/workflows/quality.yml
├── backend
│   ├── src/main/java/com/playspace/api
│   │   ├── championship, community, court, modality
│   │   ├── notification, partner, payment, reservation
│   │   ├── report, security, settings e user
│   │   └── config e common
│   ├── src/main/resources/db/migration
│   └── src/test
├── docs/screenshots
├── frontend
│   ├── src/components e src/contexts
│   ├── src/features
│   ├── src/lib e src/styles
│   └── src/test
├── .env.example
└── docker-compose.yml
```

## Segurança

- Spring Security em modo stateless e BCrypt para senhas;
- JWT assinado com chave de no mínimo 256 bits e expiração configurável;
- segredo efêmero apenas no profile `demo`; configuração obrigatória nos demais ambientes;
- autorização por papel e propriedade do recurso no backend;
- DTOs, Bean Validation e mensagens de erro sem stack trace para o cliente;
- identificador de correlação para relacionar resposta e log técnico;
- CORS configurável por ambiente e endpoints administrativos protegidos;
- consultas de disponibilidade não expõem identidade ou observações de reservas de terceiros;
- validações transacionais e unicidade no banco onde a concorrência é relevante;
- dependências JavaScript auditadas no gate de qualidade.

## Performance e experiência de uso

- carregamento sob demanda das áreas e páginas com `React.lazy`;
- chunks separados para React, gráficos, ícones e domínios funcionais;
- busca global com debounce e navegação por teclado;
- disponibilidade carregada por intervalo, com deduplicação de requisições simultâneas;
- feeds, campeonatos e buscas de parceiros paginados, além de consultas agregadas no backend;
- imagens WebP, lazy loading e cache de assets versionados no Nginx;
- layouts adaptativos para desktop, notebook, tablet e celulares;
- skeletons, estados vazios, mensagens amigáveis, toasts e confirmações em ações destrutivas;
- tema claro/escuro, foco visível, suporte a redução de movimento e alvos de toque adequados.

## Limitações conhecidas

As limitações abaixo são explícitas para evitar overclaim de portfólio:

- PIX, cartão, comprovante e estorno são demonstrativos; não existe gateway homologado nem webhook financeiro;
- impressão/PDF depende do recurso de impressão do navegador na interface, embora a API também ofereça exportação PDF;
- notificações são persistidas no produto, mas não há provedor externo de e-mail ou push;
- avatares no modo conectado usam URL pública; não há object storage para upload binário;
- o assistente é baseado em regras e dados internos, sem modelo de IA externo;
- a SPA armazena o JWT no `localStorage`; ainda não há BFF/cookie HttpOnly, refresh token ou revogação centralizada;
- a proteção de borda não inclui rate limiting distribuído;
- os testes de integração usam H2 em modo PostgreSQL; o CI valida a stack real com smoke test, mas ainda não executa testes de serviço via Testcontainers;
- não há suíte E2E de navegador no CI; os fluxos críticos são cobertos por testes de componentes, integração e validação manual;
- o modo local `VITE_DEMO_MODE=true` é isolado do PostgreSQL e existe somente para demonstração offline intencional.
- alguns endpoints operacionais históricos ainda expõem projeções de entidades JPA por compatibilidade; a migração integral para DTOs pode ser feita de forma incremental;
- parte das estatísticas é agregada em memória, adequada ao volume de demonstração; em escala maior, deve migrar para consultas agregadas e paginação no banco.

## Roadmap curto

- adicionar testes E2E dos fluxos login → reserva → pagamento → agenda → cancelamento;
- executar testes de integração do backend com PostgreSQL via Testcontainers;
- integrar gateway com webhook, object storage e provedores de e-mail/push;
- evoluir a sessão para BFF ou cookie HttpOnly, rotação/revogação e rate limiting;
- publicar uma implantação demonstrativa com TLS, observabilidade e backup automatizado.

## Autor

Desenvolvido por **Matheus Samuel** como projeto de portfólio Java Full Stack.

---

O PlaySpace foi construído para mostrar um produto integrado e verificável: regras no servidor, dados persistidos, autorização real, interface responsiva, infraestrutura reproduzível e limitações apresentadas com transparência.
