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

## Usando com o projeto Supabase de produção

O projeto `slimfit-pulse` (região São Paulo) já tem as migrations aplicadas e os
dados iniciais de `supabase/dados_iniciais.sql`: academia, sala, tipos SlimFit e
Circuito, pulseiras 40–52. Não tem alunas nem grade: isso se cadastra na gestão.

1. Crie `apps/web/.env.local` (nunca vai para o git):

   ```bash
   NEXT_PUBLIC_SUPABASE_URL=https://<ref-do-projeto>.supabase.co
   NEXT_PUBLIC_SUPABASE_ANON_KEY=<chave publishable, Settings → API Keys>
   SUPABASE_SERVICE_ROLE_KEY=<chave secret, Settings → API Keys>
   NEXT_PUBLIC_ACADEMIA_ID=00000000-0000-0000-0000-00000000a001
   ```

   A chave secreta só é usada no servidor, para gerar o acesso das alunas ao app.
   Sem ela, a gestão funciona, mas o botão "Gerar link de acesso" fica bloqueado.

2. Crie o primeiro admin: no painel do Supabase, **Authentication → Users → Add user →
   Create new user**, com e-mail, senha e "Auto Confirm User" marcado. Depois, no
   **SQL Editor**:

   ```sql
   insert into public.usuarios (academia_id, auth_user_id, perfil, nome, email)
   select '00000000-0000-0000-0000-00000000a001', id, 'admin', 'Seu Nome', email
   from auth.users where email = 'seu-email@exemplo.com';
   ```

3. Recomendado: em **Authentication → Sign In / Providers → Email**, desligue
   "Allow new users to sign up" (os logins nascem só pela gestão) e, se quiser que o
   link de acesso dure mais, aumente "Email OTP Expiration" (padrão 1 h, máximo 24 h).

4. `pnpm install` e `pnpm dev`; entre em http://localhost:3000/login.

### Acesso das alunas ao app

Na ficha da aluna (com e-mail cadastrado), **Gerar link de acesso** cria o login dela
e mostra um link para mandar pelo WhatsApp. Ela abre, cria a senha e já entra. Se ela
esquecer a senha, o mesmo botão gera um link de nova senha. O link não depende do envio
de e-mail do Supabase (que no plano gratuito só manda para a própria equipe).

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

Gestão (fase 2):

| Tela | Quem | O que faz |
| --- | --- | --- |
| Alunas | admin e professora | Cadastro com foto, nascimento, peso, altura, sexo e FC máx (idade ou manual); link de acesso ao app. O admin também cadastra a equipe. |
| Horários | admin edita, professora vê | Grade semanal, "Gerar aulas" e próximos 7 dias. |
| Tipos de aula | admin | Zona-alvo e pontos por minuto em cada zona. |
| Pulseiras | admin | Número, modelo, ID Bluetooth/ANT+, manutenção, última aluna; excluir em lote ou pela ficha (com histórico, arquiva — D25). |

PAR-Q está em espera (D20): o sistema novo da academia já tem o PAR-Q.

### 6. Testes

Regras de negócio e RLS do banco (desfaz tudo ao final):

```bash
psql postgresql://postgres:postgres@127.0.0.1:54322/postgres -v ON_ERROR_STOP=1 -f supabase/tests/regras.sql
```

Regras compartilhadas (TypeScript) e validações da gestão:

```bash
pnpm --filter @slimfit/shared test
```

```bash
pnpm --filter @slimfit/web test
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
