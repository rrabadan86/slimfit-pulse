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
   "Allow new users to sign up" (os logins nascem só pela gestão).

4. `pnpm install` e `pnpm dev`; entre em http://localhost:3000/login.

### Acesso das alunas ao app

Quem tem Gmail entra com o Google, sem link. Para as outras, na ficha da aluna (com e-mail, data de nascimento e
celular), **Gerar link de acesso** cria um link e abre a conversa dela no WhatsApp. Ela confirma a data de nascimento e
os 4 últimos números do celular, cria a senha e já entra. O link vale 24 horas, é bloqueado depois de 5 erros e um link
novo cancela o anterior. Se ela esquecer a senha, o mesmo botão serve. Nada depende do envio de e-mail do Supabase.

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

Gerar capturas PNG das telas (aula ao vivo, pulseiras, configurações, aula da vez, adicionar aluna) em `apps/tv/preview/build/capturas`:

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

#### Conectar a TV ao banco (uma vez)

1. Endereço e chave pública no `apps/tv/local.properties` (não vai para o git), antes de gerar o APK:

   ```properties
   slimfit.supabase.url=https://SEU-PROJETO.supabase.co
   slimfit.supabase.chave=sb_publishable_...
   ```

2. Login exclusivo da TV: no Supabase, **Authentication → Users → Add user → Create new user**,
   com um e-mail só para a TV (ex.: `tv.sala@seudominio.com`), senha forte e "Auto Confirm User".
3. Dar o perfil de professora a esse login (Supabase → SQL Editor), trocando o e-mail:

   ```sql
   insert into public.usuarios (academia_id, auth_user_id, perfil, nome, email)
   select '00000000-0000-0000-0000-00000000a001', id, 'coach', 'TV da sala', email
   from auth.users where email = 'tv.sala@seudominio.com';
   ```

4. Na TV: **Configurações → Login da TV** (e-mail e senha) e depois **Qual TV é esta**
   (se só houver um receptor cadastrado, a TV escolhe sozinha).

#### Telas

- **O dia** (fora do horário): relógio, a próxima aula e as aulas de hoje, com uma bolinha por vaga. No topo: **Aula avulsa**, **Pulseiras** e **Configurações**.
- **Chegada** (da abertura da vinculação até o início): contagem, desafio do dia e um lugar por pulseira. Uma pulseira que liga chama o foco: OK pergunta
  "De quem é?", com quem costuma vir naquele horário primeiro. O sensor próprio entra com um OK. Também dá para usar **Adicionar aluna** ou um lugar livre,
  com ou sem internet. **Iniciar aula** começa com 3, 2, 1. Aula já em andamento (TV religada) abre sozinha.
- **Aula ao vivo**: cards em tempo real; 1 batimento a cada 5 s por aluna vai para o banco;
  sem internet a aula continua e os dados ficam guardados na TV até voltar. **Finalizar aula**
  grava pontos, calorias e minutos por zona; **Próxima aula** volta para a aula da vez.
- **Resultado**: depois do pódio (e ao tocar numa aula feita em "Aulas de hoje"), um card por aluna com pontos, calorias e
  minutos em cada zona. **Pontos** é a posição oficial, a mesma do app; **Calorias** só muda a ordem na TV.
- **Limite de bpm** (gestão, no cadastro da aluna): acima dele, o card avisa "Baixe para 135". Só a equipe vê o cadastro do limite.
- **Pulseiras**: todos os números com batimento, sinal, bateria e quem está usando. Pulseira ligada que ainda não tem número aparece
  sozinha como **Nova**: OK nela e escolha o número. Num número que já tem sensor, OK leva a **Trocar número** e **Desvincular sensor**.
  Pede "Dispositivos próximos" (Android 12+) ou Localização (Android ≤ 11). Feche outros apps conectados à pulseira
  (Coospo, Strava, relógio).
- **Configurações**: login, qual TV é esta, atualização, **Aula de teste** (só com as pulseiras ligadas, sem gravar) e
  **Simulador** (9 alunas fictícias, sem banco).
- **Retomar ou recomeçar** (aula finalizada, ainda no horário previsto): no fim da aula ou tocando
  no card dela em "Aulas de hoje". Retomar continua com os pontos; recomeçar zera tudo (D30).
- **Atualizar para x.y.z**: aparece quando há versão nova já baixada (ver abaixo).

#### Atualizar a TV (sem reinstalar)

1. Uma vez: guarde a chave de assinatura `slimfit-tv.jks` (fora do git) e aponte para ela no
   `apps/tv/local.properties`:
   ```properties
   slimfit.assinatura.arquivo=C:/caminho/seguro/slimfit-tv.jks
   slimfit.assinatura.senha=...
   ```
2. Aumente `versionCode` e `versionName` em `apps/tv/app/build.gradle.kts` e gere o APK:
   ```bash
   cd apps/tv && ./gradlew :app:assembleRelease
   ```
   O APK sai em `apps/tv/app/build/outputs/apk/release/app-release.apk`. Renomeie para
   `x.y.z-vN.apk` (ex.: `0.4.1-v9.apk`).
3. Em **Gestão → Configurações → App da TV**, envie o arquivo (só admin).
4. Em até 1 h (ou em Configurações → Procurar atualização) a TV baixa e mostra **Atualizar para x.y.z**.
   Um toque e depois **Instalar** no Android. Na primeira vez o Android pede para permitir
   "instalar apps desconhecidos" para o SlimFit.

Sem a mesma chave o Android recusa a atualização. A primeira troca, da build debug 0.3.x para a
0.4.0, exige desinstalar o app uma vez e entrar de novo com o login da TV (D29).

**Segunda TV (espelho, D64):** cadastre em Gestão → Configurações → App da TV → **+ Cadastrar TV**, como espelho da sala da aula.
Na TV nova, instale o mesmo APK, entre com o login da TV e escolha o nome dela em Configurações → Qual TV é esta. As duas TVs
precisam da versão 0.11.0 ou mais nova e de internet. Nunca escolha a principal em dois aparelhos.

Voltar (controle remoto) retorna à tela anterior. Os receptores ANT+ ainda são stubs documentados
em `apps/tv/core/src/main/kotlin/br/com/slimfit/pulse/receiver/Stubs.kt`. Decisões: D11, D26 a D31
em `docs/DECISOES.md`.

## Publicar a gestão na VPS (sfpulse.paineis.tech)

A gestão roda num contêiner Docker na VPS. O Caddy, que já atende os outros painéis, faz o HTTPS e
repassa para ela. Os arquivos estão em `deploy/`; decisão D33.

**0. Ver como a VPS está montada** (uma vez):
```bash
docker ps --format '{{.Names}}  {{.Image}}  {{.Ports}}'
systemctl is-active caddy
```
- Se `systemctl` responder `active`, o Caddy roda direto na VPS e o Caddyfile fica em `/etc/caddy/Caddyfile`.
- Se ele não responder e o Caddy aparecer no `docker ps`, ele roda num contêiner. Use a variante do passo 4.
- Sem Docker instalado: `curl -fsSL https://get.docker.com | sudo sh`.

**1. DNS:** no painel do domínio paineis.tech, crie um registro **A** `sfpulse` com o IP da VPS.

**2. Código e variáveis:**
```bash
cd /opt && sudo git clone https://github.com/rrabadan86/slimfit-pulse.git && cd slimfit-pulse
sudo git checkout claude/upbeat-faraday-zcit0v
sudo cp deploy/env.exemplo deploy/.env && sudo nano deploy/.env
```
Preencha as 4 linhas. A `SUPABASE_SERVICE_ROLE_KEY` (Supabase → Project Settings → API keys →
secret) fica só nesse arquivo, que não vai para o git.

**3. Subir:**
```bash
sudo docker compose -f deploy/docker-compose.yml up -d --build
curl -I http://127.0.0.1:3010/login
```
A gestão escuta só em `127.0.0.1:3010`: de fora, ela só é acessível pelo Caddy.

**4. Caddy:** acrescente o bloco de `deploy/Caddyfile.exemplo` ao Caddyfile e recarregue:
```bash
sudo systemctl reload caddy
```
O certificado HTTPS sai sozinho em alguns segundos, desde que o DNS já aponte para a VPS.
*Caddy em contêiner:* troque `127.0.0.1:3010` por `host.docker.internal:3010` (com
`extra_hosts: ["host.docker.internal:host-gateway"]` no compose do Caddy), ou coloque os dois
contêineres na mesma rede Docker e use `slimfit-pulse-gestao:3000`. Depois, `docker exec <caddy> caddy reload --config /etc/caddy/Caddyfile`.

**5. Supabase → Authentication → URL Configuration:** em *Site URL*, ponha `https://sfpulse.paineis.tech`
e, em *Redirect URLs*, acrescente `https://sfpulse.paineis.tech/**`. Sem isso, os links de convite e de
acesso das alunas apontam para o endereço antigo.

**Atualizar depois:**
```bash
cd /opt/slimfit-pulse && sudo git pull && sudo docker compose -f deploy/docker-compose.yml up -d --build
```
Logs: `sudo docker logs -f slimfit-pulse-gestao`.

## Segurança e dados

- Nada de chaves, senhas ou dados reais de alunas no repositório. Todos os nomes do seed e do simulador são fictícios.
- Toda tabela tem `academia_id` e RLS ativa; ver `supabase/migrations`.
- A chave `service_role` nunca vai para o navegador nem para a TV.
