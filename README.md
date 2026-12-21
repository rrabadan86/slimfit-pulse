# SlimFit Pulse

Sistema de frequencímetro da SlimFit (substitui o Moovz). A especificação, fonte
da verdade, está em [`docs/SPEC.md`](docs/SPEC.md); decisões tomadas onde a spec
estava em aberto estão em [`docs/DECISOES.md`](docs/DECISOES.md).

## Estrutura

| Pasta | O que é |
| --- | --- |
| `apps/web` | Next.js (App Router) + TypeScript + Tailwind. Gestão (admin/coach) e app da aluna (PWA instalável). |
| `apps/tv` | App Android nativo (Kotlin + Jetpack Compose) para a TV box. `core/` é Kotlin puro (receptores, simulador, regras); `app/` é a interface. |
| `packages/shared` | Tipos e regras de negócio em TypeScript: zonas, pontos, calorias (Keytel), minutos ativos, limpeza de batimentos, "aula da vez". |
| `supabase` | Migrations SQL (schema + RLS por perfil e academia), seed com dados fictícios. |

## Pré-requisitos

- Node.js 20+ e pnpm 10 (`corepack enable`)
- Docker (para o Supabase local)
- Para a TV: **JDK 17 ou 21** (o Gradle 8.14 + Kotlin 2.1 do projeto não roda no JDK 25 que vem nas versões recentes do Android Studio; use, por exemplo, o Temurin 21) e Android SDK com a plataforma API 35

## Rodando localmente

### 1. Dependências

```bash
pnpm install
```

### 2. Banco (Supabase local)

```bash
pnpm db:start
```

```bash
pnpm db:reset
```

`db:reset` aplica as migrations de `supabase/migrations` e o `supabase/seed.sql`
(1 academia, 1 sala, tipos SlimFit e Circuito, pulseiras 40–49, 12 alunas
fictícias e a grade semanal). O Studio fica em http://127.0.0.1:54323.

### 3. Variáveis de ambiente

```bash
cp .env.example apps/web/.env.local
```

Preencha `NEXT_PUBLIC_SUPABASE_ANON_KEY` e `SUPABASE_SERVICE_ROLE_KEY` com o que
`supabase status` mostrar. Nunca commite esse arquivo.

### 4. Criar um usuário admin local

O seed não cria logins nem senhas. Para entrar na gestão:

1. No Studio, em **Authentication → Users → Add user**, crie um usuário com seu e-mail de teste.
2. No **SQL Editor**, ligue-o à academia como admin:

```sql
insert into public.usuarios (academia_id, auth_user_id, perfil, nome)
select '00000000-0000-0000-0000-00000000a001', id, 'admin', 'Admin Local'
from auth.users where email = 'seu-email-de-teste@example.com';
```

Para testar como aluna, faça o mesmo e atualize uma das alunas fictícias:
`update usuarios set auth_user_id = '<id>' where nome = 'Ana Paula Exemplo';`

### 5. Web app

```bash
pnpm dev
```

Abre em http://localhost:3000. `/gestao` exige perfil admin ou coach; `/aluna`, perfil aluna.

### 6. Testes

Regras de negócio e RLS do banco (desfaz tudo ao final):

```bash
psql postgresql://postgres:postgres@127.0.0.1:54322/postgres -v ON_ERROR_STOP=1 -f supabase/tests/regras.sql
```

Regras compartilhadas (TypeScript):

```bash
pnpm --filter @slimfit/shared test
```

### 7. App da TV

Módulos em `apps/tv`:

| Módulo | O que é | Precisa de Android SDK? |
| --- | --- | --- |
| `:core` | Kotlin puro: `HeartRateReceiver`, `SimulatedReceiver`, stubs BLE/ANT+, motor da aula, regras | não |
| `:preview` | A mesma tela em Compose Desktop, ligada ao simulador | não |
| `:app` | O APK da TV box (entra no build só quando há SDK) | sim |

Testes do núcleo (só JDK 17 ou 21):

```bash
cd apps/tv && ./gradlew :core:test
```

Ver a tela "Aula ao vivo" no computador, sem TV (janela 1280×720; Tab/Enter fazem o papel do D-pad):

```bash
cd apps/tv && ./gradlew :preview:run
```

Gerar capturas PNG das telas (aula em 720p, 1080p e 4 alunas; início; teste de sinal) em `apps/tv/preview/build/capturas`:

```bash
cd apps/tv && ./gradlew :preview:capturar
```

APK de debug (precisa do Android SDK; defina `sdk.dir` em `apps/tv/local.properties` ou `ANDROID_HOME`):

```bash
cd apps/tv && ./gradlew :app:assembleDebug
```

Instalar na TV box (com depuração USB/rede ativada):

```bash
adb install -r apps/tv/app/build/outputs/apk/debug/app-debug.apk
```

Nesta versão de testes o app abre numa tela inicial com duas opções:

- **Teste com pulseira Bluetooth**: usa o receptor BLE real
  (`apps/tv/app/src/main/kotlin/br/com/slimfit/pulse/tv/receiver/android/AndroidBleHeartRateReceiver.kt`,
  perfil padrão Heart Rate 0x180D; testado com a Coospo HW9). Mostra a tela "Teste de sinal"
  (bpm, bateria, RSSI) e abre uma aula só com as pulseiras reais: a escolhida vira o card "Você"
  (pulseira 50) e cada outra conectada ganha o seu card. Pede a permissão "Dispositivos próximos" (Android 12+) ou Localização
  (Android ≤ 11). Feche outros apps conectados à pulseira (Coospo, Strava, relógio): ela aceita
  poucas conexões ao mesmo tempo.
- **Aula com simulador**: 9 alunas fictícias nas pulseiras 40–48; a 49 liga sozinha entre 20 s
  e 80 s para mostrar o aviso "Pulseira 49 ligada sem aluna".

Voltar (controle remoto ou gesto do celular) retorna à tela anterior. Os receptores ANT+ ainda
são stubs documentados em `apps/tv/core/src/main/kotlin/br/com/slimfit/pulse/receiver/Stubs.kt`.

## Segurança e dados

- Nada de chaves, senhas ou dados reais de alunas no repositório. Todos os nomes do seed e do simulador são fictícios.
- Toda tabela tem `academia_id` e RLS ativa; ver `supabase/migrations`.
- A chave `service_role` nunca vai para o navegador nem para a TV.
