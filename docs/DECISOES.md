# Decisões

Registro das decisões tomadas onde a [SPEC](SPEC.md) estava em aberto ou ambígua.
Cada item diz o que foi decidido, por quê e se ainda precisa de confirmação.

## 2026-12-21 — Sessão de fundação

### D1. Regra 3 da vinculação: confirmada
Enquanto houver aula `em_andamento` na sala, a próxima **não** abre para vinculação,
mesmo faltando menos de 15 min. Nunca há duas "aulas da vez" ao mesmo tempo.
Aprovado pelo Rodrigo nesta sessão. Implementado em `packages/shared/src/aulaDaVez.ts`.

### D2. Zona-alvo confirmada; pontos por zona **provisórios**
- SlimFit: zona-alvo **Z4** (como no mockup).
- Circuito: zona-alvo **Z3** — confirmado pelo Rodrigo em 2026-12-21.
- Pontos por minuto, ambos os tipos: Z1=0, Z2=1, Z3=2, Z4=3, Z5=4 — *provisório*.
Os valores ficam no banco (`tipos_aula.pontos_por_zona`) e são editáveis na gestão;
nenhum valor fica fixo no código.

### D3. FC máxima pela idade: Tanaka
`FCmáx = 208 − 0,7 × idade`, arredondada. Quando `fc_max_manual` estiver preenchida,
ela prevalece.

### D4. Limpeza de dados de batimento
- Leituras fora de **30–230 bpm** são descartadas.
- Variação acima de **25 bpm por segundo** em relação à última leitura aceita é
  descartada como salto impossível (ex.: 90 → 190 em 1 s).
- Depois de 3 leituras seguidas rejeitadas por salto que concordam entre si
  (±10 bpm), o novo patamar é aceito — evita travar a aluna num valor antigo
  depois de um reposicionamento da pulseira.
- Quedas de até **10 s**: repete-se o último valor (o card não pisca).
- Acima de 10 s sem leitura válida: "sem sinal" — não conta ponto, caloria nem minuto.

### D5. Acumulação de pontos, calorias e minutos
Tudo é calculado por segundo a partir das leituras (com o preenchimento de D4):
pontos = Σ pontos_por_min(zona) × Δt/60. Abaixo de 50% da FC máx a aluna está
"abaixo de Z1" e não pontua. "Minuto ativo" conta a partir de 60% inclusive
(o mesmo limite onde começa Z2). Valores agregados são arredondados só na exibição
e no fechamento da participação.

### D6. Calorias: Keytel et al. (2005), sem VO2máx
kcal/min = (−55,0969 + 0,6309·FC + 0,1988·peso + 0,2017·idade) / 4,184 (homens)
kcal/min = (−20,4022 + 0,4472·FC − 0,1263·peso + 0,074·idade) / 4,184 (mulheres).
Valores negativos (FC muito baixa) contam como zero.

### D7. `academia_id` em todas as tabelas
A spec omite o campo em algumas tabelas (`pulseiras`, `tipos_aula`, `parq`,
`participacoes`, `leituras_fc`...). Seguindo a regra geral, **todas** levam
`academia_id`, e um gatilho valida que ele bate com o da tabela-mãe.

### D8. Login das alunas fictícias
`usuarios.auth_user_id` é opcional e único. O seed **não** cria contas de login
nem senhas. O README explica como criar um admin local pelo Supabase Studio e
ligá-lo a um `usuarios`.

### D9. TV box: minSdk 24 (Android 7.0)
Versão do Android da TV box Intelbras não confirmada. `minSdk 24` cobre
praticamente todas as TV boxes atuais. Confirmar no aparelho.

### D10. Arquivo SPEC.md duplicado na raiz
Havia uma cópia idêntica de `docs/SPEC.md` na raiz; foi removida para manter uma
única fonte da verdade.

### D11. A TV entra no Supabase com uma conta de perfil `coach`
A spec só define os perfis admin, coach e aluna. A TV precisa iniciar/finalizar
aulas e gravar leituras — exatamente o que o coach pode. Para não inventar um
perfil novo, a TV usa uma conta própria com perfil `coach`. Se no futuro for
preciso distinguir (ex.: auditoria), criar o perfil `tv`.

### D12. Vinculação só por função no banco
A aluna não insere em `participacoes` direto (RLS bloqueia). O app chama
`vincular_pulseira(aula, pulseira)` / `desvincular_pulseira(aula)`, que aplicam a
regra da aula da vez, pulseira ativa e livre, e vagas. A grade de pulseiras vem
de `pulseiras_da_aula(aula)`, que não revela qual aluna está com cada pulseira.
Se a aluna já estiver na aula, vincular de novo **troca** a pulseira.

### D13. "Nunca duas aulas ao mesmo tempo" também no banco
Além da restrição pedida na spec (uma pulseira por participação em aula
`em_andamento`, via índice único parcial sobre `participacoes.aula_status`,
espelho de `aulas.status` mantido por gatilho), há um índice único parcial que
impede duas aulas `em_andamento` na mesma sala.

### D14. Aulas são geradas a partir da grade
`gerar_aulas(academia, de, até)` cria as aulas (idempotente) copiando sala, tipo,
início previsto (no fuso da academia) e duração. Mudar a grade não reescreve
aulas já geradas.

### D15. Tela da TV compartilhada com uma prévia em Compose Desktop
Os composables da TV (`apps/tv/app/src/main/kotlin/.../tv/ui`) não usam APIs
Android, e o módulo `:preview` os compila também para desktop. Assim a tela pode
ser revisada no computador (`:preview:run` / `:preview:capturar`) sem TV box nem
Android SDK. Regras: nada de `android.*` nem `R.` dentro de `tv/ui`.
A tela é desenhada numa prancheta de 1280×720 dp (as medidas do mockup) e a
densidade é ajustada para ocupar a TV inteira em qualquer resolução.

### D16. Fontes do mockup ainda não embutidas
**Resolvida na D87.**
O mockup usa Inter e Space Grotesk; por ora a TV usa a fonte padrão do sistema.
Embutir as fontes (licença OFL) fica para a próxima iteração visual.

### D17. Card da TV: detalhes não especificados
- Sem sinal há mais de 10 s: card cinza "SEM SINAL · Aproxime-se da TV".
- Alerta >95% por 2 min: borda amarela grossa e faixa superior vermelha com "ATENÇÃO >95%".
- Bateria e sinal ficam vermelhos só com bateria ≤ 20% ou sinal fraco/ausente.
- Tendência: média dos últimos 5 s contra os 5 s anteriores (±2 bpm = estável).
- Mini gráfico: % da FC máx a cada 5 s nos últimos 5 min (60 pontos); só aparece depois de 30 s com sinal,
  para não virar um tracinho no início (ajuste pedido após a primeira prévia).
- Grade: 1 aluna → 1 coluna; 2–4 → 2; 5–9 → 3; 10+ → 4. O conteúdo do card escala com o espaço.
- "Finalizar aula" pede confirmação (evita toque acidental no controle remoto).
- Fim de aula: por enquanto um resumo simples com os 3 primeiros; a apresentação do pódio é fase 3 (feita em D31).

### D18. Build da TV exige JDK 17–21
Gradle 8.14.3 + Kotlin 2.1.0 + AGP 8.7.3 não rodam no JDK 25 (o que vem nas
versões recentes do Android Studio): o build falha com o erro "25.0.4.1".
Por ora, usar JDK 17 ou 21 (`JAVA_HOME`). Atualizar Gradle/Kotlin/AGP para
versões compatíveis com o JDK 25 fica como tarefa separada, testada na máquina
com SDK.

### D19. Receptor Bluetooth real e modo de teste no app da TV
- Primeiro receptor real: **BLE 0x180D**, validado com a Coospo HW9 do Rodrigo. Os de ANT+ continuam stubs.
- A busca não usa filtro de hardware por UUID: aceita quem anuncia 0x180D **ou** tem nome conhecido
  (COOSPO, HW9, H9, Polar…), porque nem toda pulseira anuncia o serviço. A conexão GATT confirma;
  sem 0x180D a pulseira é ignorada.
- Até 9 conexões GATT simultâneas (limite a validar na TV box Intelbras, fase 1). Hoje conecta em
  **qualquer** pulseira próxima; quando houver cadastro (`pulseiras.ble_id`), só nas cadastradas.
- RSSI lido a cada 5 s; bateria lida uma vez ao conectar. Escala de barras do sinal: ≥ −70 dBm = 3,
  ≥ −82 = 2, abaixo = 1 (a mesma dos cards).
- Tela inicial provisória (simulador × pulseira Bluetooth) e "Teste de sinal" fora de Configurações,
  só para os testes. Na fase 3 a TV abre direto na aula da vez e o teste de sinal vai para Configurações.
- No modo de teste a aula mostra **só as pulseiras reais** (pedido do Rodrigo em 2026-12-21: 1 pulseira
  = 1 card). A escolhida é "Você" (pulseira 50) e as outras conectadas viram "Pulseira 51", "52"…,
  todas com a idade e o sexo escolhidos na tela (peso fixo de 70 kg, só para as kcal). O simulador
  fica só na opção "Aula com simulador". Na fase 3 os cards serão as alunas vinculadas à aula.

### D20. PAR-Q em espera
- Pedido do Rodrigo em 2026-12-21: o sistema novo da academia já tem o PAR-Q; nada de PAR-Q no
  SlimFit Pulse por enquanto. Estudar depois a integração com esse sistema.
- A tabela `public.parq` continua no banco (sem uso pela gestão), para não precisar de migração
  quando a integração vier.

### D21. Projeto Supabase de produção
- Projeto `slimfit-pulse` na organização do Rodrigo, região `sa-east-1` (São Paulo).
- Dados iniciais em `supabase/dados_iniciais.sql` (academia, sala, tipos, pulseiras 40–52, TV);
  `seed.sql` continua só para desenvolvimento, com dados fictícios.
- A academia usa o mesmo UUID do seed (`…a001`), o de `NEXT_PUBLIC_ACADEMIA_ID`.

### D22. Acesso das alunas por link, não por e-mail
- Login por e-mail e senha (escolha do Rodrigo). O e-mail padrão do Supabase só envia para a
  própria equipe e tem limite de poucos envios por hora; por isso a gestão **gera o link** de
  convite (`auth.admin.generateLink`) e mostra para mandar pelo WhatsApp.
- O link aponta para `/auth/confirmar?token_hash=…`, que valida no servidor (`verifyOtp`) e leva a
  `/definir-senha`. Quem já tem login recebe um link de nova senha (tipo `recovery`).
- Quando houver SMTP próprio (ex.: Resend), dá para também mandar por e-mail.

### D23. Quem cadastra o quê na gestão
- Professora (coach) cadastra e edita **alunas**; equipe, tipos de aula, horários e pulseiras só o
  admin. A professora vê os horários (só leitura).
- Ligar um login a um cadastro (`auth_user_id`) só pelo servidor (chave de serviço) ou pelo admin
  (gatilho `app.proteger_login`).
- Fotos num bucket **privado** (`fotos/<academia>/<usuario>-<carimbo>.jpg`, até 5 MB), lidas por
  URL temporária; nome novo a cada envio, para não ficar foto velha em cache.

### D24. Editar um horário refaz as aulas futuras sem alunas
- As aulas guardam uma cópia de horário, tipo e duração da grade. Ao salvar ou desativar um
  horário, as aulas futuras ainda agendadas **e sem nenhuma aluna vinculada** são apagadas e
  geradas de novo até a data já gerada. Aulas com alunas vinculadas não mudam sozinhas.
- "Gerar aulas" cria a partir de hoje, de 2 a 12 semanas, sem duplicar.


### D25. Excluir pulseira: apaga ou arquiva
- Pedido do Rodrigo: excluir em lote na lista e excluir dentro da pulseira.
- Pulseira **nunca usada** em aulas é apagada de vez. Pulseira **com histórico** é arquivada
  (`pulseiras.arquivada_em`): some da lista, da TV e do app das alunas, mas as participações,
  bpm e pontos das aulas antigas continuam. Escolha do Rodrigo entre arquivar, bloquear ou apagar tudo.
- Não exclui pulseira que esteja numa aula **em andamento** (recusa o lote inteiro).
- Número, ID Bluetooth e ID ANT+ só são únicos entre as não arquivadas: dá para cadastrar outra
  "40" depois de arquivar a antiga. Restaurar falha se o número ou um ID já estiver em outra.
- Só admin (`excluir_pulseiras`, `restaurar_pulseira`, rodando com a RLS de quem chamou).

### D26. A professora também vincula alunas (pela TV e pela gestão)
- Exceção à regra 1 da vinculação ("a aluna só vincula pelo próprio app"), pedida pelo Rodrigo:
  serve enquanto o app da aluna não existe e depois como plano B (aluna sem celular).
- `equipe_vincular(aula, aluna, pulseira)`: mesmas regras do app (pulseira em manutenção ou
  arquivada, pulseira com outra aluna, turma cheia). Vincular de novo troca a pulseira.
  - Na **gestão** vale para qualquer aula agendada que ainda não terminou (montar a turma antes).
  - Na **TV** vale para a aula da vez, inclusive em andamento (aluna atrasada).
- `equipe_desvincular`: com a aula em andamento, só tira quem ainda não tem batimentos.
- Início e fim pela TV (`tv_iniciar_aula`, `tv_finalizar_aula`) levam o horário em que a
  professora tocou no botão, para a TV poder mandar depois se estiver sem internet. Repetir a
  chamada não dá erro. O banco aceita até 6 h no passado e 2 min no futuro.
- O resultado (pontos, calorias, minutos por zona) é calculado na TV e gravado no fim; a posição
  é calculada no banco, por pontos.

### D27. TV conectada ao banco: login próprio, cliente pequeno e fila offline
- **Login exclusivo da TV** (escolha do Rodrigo): um usuário do Supabase Auth com perfil
  `coach`, digitado uma vez em Configurações. A TV usa a RLS da equipe (`app.e_equipe`); a chave
  `service_role` nunca vai para o aparelho. O login fica guardado e o token é renovado sozinho.
- Endereço e chave **pública** do Supabase entram no APK pelo `apps/tv/local.properties`
  (`slimfit.supabase.url`, `slimfit.supabase.chave`), que não vai para o git.
- **Mudança do plano:** em vez da biblioteca supabase-kt, um cliente HTTP pequeno no `:core`
  (OkHttp + JSON). Motivo: a supabase-kt precisa de inicialização Android e não dá para testar
  no JVM puro; o cliente próprio tem testes com servidor falso e roda contra o banco real no
  teste de integração opcional.
- Em Configurações escolhe-se o **receptor** (qual TV/sala é esta); com um só, escolhe sozinha.
- **Fila offline em arquivo**: início, batimentos (1 a cada 5 s por aluna) e fim da aula entram
  numa fila gravada no aparelho e são enviados na ordem quando houver internet. Erro de regra do
  banco descarta a operação para não travar a fila. Aula finalizada com o fim ainda na fila não
  reabre sozinha.
- Se a TV **reiniciar no meio da aula** (pedido do Rodrigo): a cada 10 s ela grava no aparelho
  os totais de cada aluna (pontos, calorias, minutos por zona, gráfico). Ao religar, retoma o
  cronômetro pelo horário de início do banco e soma esses totais: perde no máximo os 10 s antes
  de desligar. O tempo com a TV desligada não conta (não havia leitura). Se a aula for retomada
  em **outra** TV, os totais começam do zero ali.
- Sincronia: aula da vez a cada 20 s, fila a cada 10 s, sinal de vida e bateria das pulseiras a
  cada 30 s, cadastro das pulseiras a cada 2 min.
- **Vincular ID Bluetooth pela TV** (Teste de sinal → "Vincular à pulseira nº…"): grava o
  `ble_id` na pulseira escolhida e tira de outra que estivesse com o mesmo ID.

### D28. Regra 3 confirmada e a tela da aula da vez com o dia
- Rodrigo confirmou: enquanto uma aula estiver em andamento, a próxima **não abre** para
  vinculação, mesmo passando do horário. A TV **não finaliza sozinha**; quem finaliza é a
  professora (a TV pergunta "Finalizar aula?" 10 min depois do fim previsto).
- Tela da aula da vez (mockup aprovado): a aula da vez no centro; à esquerda as aulas que já
  aconteceram hoje (alunas/vagas e duração real), à direita as próximas (alunas já vinculadas
  e horário em que abrem).
- Na TV, tocar no card de uma aluna abre **Trocar pulseira** ou **Tirar da aula** (antes
  faltava; na gestão já existia). Tirar da aula só vale enquanto a aluna não tem batimentos.

### D29. Atualização da TV sem reinstalar (pedido do Rodrigo)
- O admin publica o APK em **Gestão → Configurações → App da TV**. O nome do arquivo segue
  `x.y.z-vN.apk` (versão e número), e o número precisa ser maior que o da última versão. O
  navegador calcula o SHA-256 e envia para o bucket privado `apps-tv`; a tabela `versoes_tv`
  guarda versão, número, tamanho, hash e notas.
- A TV procura versão nova 30 s depois de abrir e depois a cada 1 h, **nunca durante a aula**.
  Ela baixa sozinha, confere o SHA-256 e mostra o botão **Atualizar para x.y.z** na aula da vez
  e no Menu. Quem instala é a professora: o Android exige um toque em **Instalar** (sem
  administrador de dispositivo, nenhum app instala sem confirmação). Na primeira vez o Android
  pede para permitir "instalar apps desconhecidos" para o SlimFit.
- O APK de produção é **release assinado** com a chave `slimfit-tv`, que fica fora do git (com o
  Rodrigo). Toda versão nova precisa ser assinada com **a mesma chave**: sem ela o Android recusa
  a atualização, e só desinstalando dá para trocar.
- A troca da build debug (0.3.x) para a release (0.4.0) exige **desinstalar uma vez**, porque a
  assinatura é outra. Depois disso, as próximas versões chegam pelo botão.

### D30. Retomar ou recomeçar uma aula finalizada (pedido do Rodrigo)
- Vale só enquanto ainda está no **horário previsto** da aula (início + duração) e se **nenhuma
  outra aula** estiver em andamento na sala. Precisa de internet. Na TV aparece em dois lugares:
  no botão **Retomar ou recomeçar** do fim da aula e tocando no card da aula na coluna "Hoje".
  As duas opções pedem confirmação.
- **Retomar:** a aula volta a ficar em andamento com os pontos, calorias e minutos de cada aluna
  (a TV os recebe do banco). O cronômetro segue do início original; o tempo em que ficou
  finalizada não soma pontos porque não houve leitura. As posições são recalculadas no novo fim.
- **Recomeçar do zero:** zera os totais, apaga os batimentos dessa aula e o cronômetro começa
  no toque. Alunas e pulseiras continuam vinculadas.
- Se o fim da aula ainda estiver na fila offline, a TV primeiro envia e só depois reabre (senão
  a fila fecharia a aula de novo).
- Função `tv_reabrir_aula(aula, zerar)`: é security definer só para apagar os batimentos, que a
  equipe não apaga pela RLS. Ela confere se quem chama é da equipe da academia.
- Com a aula reaberta, a próxima volta a ficar trancada para vinculação (regra 3, D28).

### D31. Apresentação do fim da aula (pódio)
- Segue o mockup TV-Podio. Cada passo dura 3,2 s: "Aula finalizada!" com kcal da turma, média
  de minutos na zona-alvo e duração → "E o pódio de hoje é…" → 3º, 2º e 1º em tela cheia na cor
  do lugar (laranja, prata, rosa), com foto grande → pódio final. O confete começa no 1º lugar.
- Pódio por **pontos**, com desempate por calorias. Só entra quem mandou batimento. Com menos de
  3 alunas, revela só as que há. Sem nenhuma, vai direto ao resumo.
- A SPEC diz "sem controle", mas a TV mostra um **Pular** discreto, para quando a próxima turma
  já está entrando. No final ficam **Próxima aula**, **Retomar ou recomeçar** (D30) e **Rever**.

### D32. Card em repouso não é "sem sinal"
- Abaixo de 50% da FC máx não existe zona (a Z1 começa em 50%). Antes, o card mostrava
  "SEM SINAL · Aproxime-se da TV" também nesse caso, mesmo com a pulseira mandando batimento:
  foi o que o Rodrigo viu com a Juliana parada, depois de retomar a aula.
- Agora o card fica **cinza-escuro** com **REPOUSO**, os bpm e "abaixo de 50%". "SEM SINAL"
  (cinza claro) só aparece quando não chega batimento há mais de 10 s. Abaixo de 50% continua
  sem contar pontos nem minutos ativos (D5).

### D33. Gestão na VPS do Rodrigo (sfpulse.paineis.tech) em vez do Vercel
- Pedido do Rodrigo: a gestão fica na VPS Ubuntu que já roda os outros painéis atrás do **Caddy**.
- Contêiner Docker (Next.js `standalone`, Node 22 Alpine, usuário sem root) publicado só em
  `127.0.0.1:3010`. O Caddy faz o HTTPS e repassa. Arquivos em `deploy/`.
- As `NEXT_PUBLIC_*` entram no build (argumentos do compose); a `SUPABASE_SERVICE_ROLE_KEY` só no
  `deploy/.env` da VPS, fora do git.
- Testado aqui: a imagem é construída e sobe, e `/login` responde 200 (355 MB). O teste dentro da
  VPS e com o Caddy fica com o Rodrigo.

### D34. App da aluna (fase 4)
- Fica no próprio web app, em `/aluna` (celular, menu embaixo: Aula, Histórico, Sair), e sobe
  junto com a gestão na VPS (D33). Segue os mockups Aluna-Vincular, Aluna-Bloqueado e Aluna-Resumo.
- **Início** (atualiza a cada 5 s):
  - vinculação fechada: cadeado, hora em que abre e contagem regressiva; abre sozinha na hora;
  - aula em andamento e a aluna fora dela: aviso "Aula das X em andamento… A das Y libera
    depois" (regra 3, D28) e o botão "Cheguei atrasada", que mostra a grade da aula em curso;
  - aberta: grade das pulseiras (livre, em uso, minha), vincular, trocar e desvincular;
  - já na aula em andamento: a pulseira dela em destaque;
  - depois de uma aula de hoje: atalho para o resumo.
- **Resumo:** posição e tamanho da turma, kcal, pontos, minutos ativos, tempo em cada zona,
  aulas na semana. A **meta semanal e a sequência ficam desligadas** (Rodrigo): a meta virá do
  plano contratado, na integração com o sistema.
- **Compartilhar:** imagem 1080×1920 (Stories) desenhada no celular; abre o compartilhamento do
  aparelho e, sem suporte, baixa a imagem.
- **Histórico:** calorias e pontos das últimas 8 semanas (semana de segunda a domingo, fuso de
  Goiânia) e a lista das aulas finalizadas.
- Banco: `aluna_aulas(aula, limite)` devolve só as aulas da própria aluna, com o tamanho da turma,
  sem expor as outras alunas.
- O aviso "Avisamos você quando abrir" (notificação push) fica para depois; por ora a tela se
  atualiza sozinha.

### D35. Correção: "Gerar link de acesso" dava "Você não tem permissão"
- O login era criado no Auth, mas o servidor (service_role) não tinha acesso ao schema `app`,
  usado pelos gatilhos de `usuarios`; a ligação do login ao cadastro falhava com
  "permission denied for schema app". Migração `20261221000011` dá o acesso; teste em `regras.sql`
  (com `discard plans`, porque o plano em cache escondia o erro).

### D36. Link de acesso: botão "Criar minha senha" e sem "0.0.0.0:3000"
- Na VPS, o `/auth/confirmar` redirecionava para `http://0.0.0.0:3000/definir-senha` (endereço
  interno do contêiner): o login da aluna era confirmado, mas o celular não abria a página, e ao
  recarregar o link já estava usado. Agora o redirecionamento é relativo.
- O link de acesso abre uma página com o botão **Criar minha senha**; o token só é usado no toque.
  Assim a prévia de link do WhatsApp (que abre o endereço sozinha) não gasta o link.

### D37. Foto no resumo e navegação mais rápida
- O card rosa do resumo (e a imagem para os Stories) mostra a **foto da aluna**; sem foto, as iniciais.
- Cada clique fazia 6 a 8 consultas ao Supabase em sequência. Agora o login é conferido
  localmente (`getClaims`, chave ES256 do projeto; se falhar, volta a consultar o Supabase), o
  cadastro é lido uma vez por página (layout e página dividem a consulta) e aparece um
  "carregando" na hora do toque (app da aluna e gestão).
- A vinculação de outro dia diz "abre **amanhã** às 06:45".

### D38. TV: card que vira (verso da aluna e da pulseira)
- Toque/OK no card vira para o lado **Aluna**; de novo, para o lado **Pulseira**; de novo, volta à
  frente. Só um card fica virado por vez e ele volta sozinho para a frente em 15 s.
- **Aluna:** foto, nome completo, idade (se houver data de nascimento), FC máx, aulas no mês,
  posição ao vivo (por pontos, desempate por calorias; "—" antes de pontuar), pico e média de hoje
  e o recorde de pontos dela. **Peso e altura não aparecem na TV** (ficam no cadastro).
- **Pulseira:** modelo, nº de série e firmware (lidos da pulseira por Bluetooth, serviço Device
  Information, quando ela informa), MAC, bateria, sinal em dBm com "bom/médio/fraco", última
  leitura, quedas de sinal nesta aula e os botões **Trocar pulseira** e **Tirar da aula**.
- Trocar a pulseira no meio da aula mantém os pontos/calorias da aluna na tela (só os dados da
  pulseira recomeçam). "Tirar da aula" segue a regra do banco: quem já tem batimentos fica.
- Banco: `tv_aula` devolve também `pulseira_modelo`, `aulas_mes` e `recorde_pontos`
  (migração `20261221000012`).

### D39. Aula avulsa criada pela TV
- Para eventos fora da grade: na pré-aula (sala sem aula aberta nem em andamento) e no Menu há o
  botão **+ Aula avulsa**. A professora escolhe o tipo de aula (a zona-alvo vem dele) e a duração
  (30/45/50/60 min, 50 marcado); a aula começa agora e vira a aula da vez da sala.
- As alunas vinculam pelo app na hora (a vinculação já está aberta) ou a professora adiciona pela TV.
- Qualquer TV logada pode criar, sem PIN. O banco recusa se já houver aula em andamento na sala
  ou se o intervalo cruzar com outra aula agendada (da grade ou avulsa): "já tem aula marcada às 19:00".
- Banco: `aulas.grade_id` passa a aceitar nulo (nulo = avulsa); a academia da aula é conferida pela
  sala. `tv_criar_aula_avulsa(sala, tipo, duração)`; `tv_aula` e `aluna_aulas` dizem se é avulsa.
  Avulsa não tem vagas da grade: o limite são as pulseiras ativas. Migração `20261221000013`.
- Gestão (Horários e página da aula), app da aluna (resumo, histórico, card) e TV mostram "avulsa".

### D40. Histórico de uso da pulseira (evitar perda de relógio)
- Na página da pulseira (gestão → Configurações → Pulseiras → número): no topo, **última com** a aluna
  (foto, turma e horário do último batimento) ou **em uso agora**; abaixo, o **histórico de uso**
  com as últimas 20 vezes: aluna, turma (tipo, dia e hora, sala, "avulsa"), hora do vínculo e último batimento.
- Aviso amarelo "confira se devolveu" quando a última aula terminou há menos de 24 h e a TV não viu a
  pulseira depois do fim (+5 min). Se a pulseira aparecer de novo para a TV, o aviso some.
- A lista de pulseiras mostra o último batimento ao lado da última aluna.
- Banco: `pulseira_historico(pulseira, limite)` (só equipe) e `pulseiras_resumo.ultimo_batimento`.
  Migração `20261221000014`.

### D41. Horário da turma no resumo e resultado das aulas feitas na TV
- Resumo e card para Stories da aluna mostram o **horário da turma** (início previsto, ex.: 19:15),
  não a hora em que a professora tocou em Iniciar (19:18). Também no histórico.
- O resumo e o card **não mostram mais quantas alunas** havia na turma ("de 1 aluna").
- TV: tocar numa aula **feita** na coluna "Hoje" abre o resultado: todas as alunas por posição
  (mesma regra do banco: pontos, empate divide a posição) com pulseira, pontos, kcal, minutos na
  zona-alvo e minutos ativos. Se a aula ainda está no horário, o botão "Retomar ou recomeçar" fica nessa tela.
- Migração `20261221000015` (`aluna_aulas.inicio` = início previsto).
- Correção (0.6.2): na coluna "Hoje" da TV, aula da grade que passou do horário sem ser iniciada
  aparecia como "✓ feita · não aconteceu". Agora mostra só "não aconteceu" (apagada, sem toque);
  "✓ feita" e o resultado só para aulas finalizadas. A aula da vez de outro dia diz
  "Amanhã às 07:00" (ou o dia da semana) em vez de "Começa às 07:00".

### D42. Início da gestão no formato do app anterior
- Mesma organização da tela inicial do app que a academia usava, com a identidade da SlimFit (mockup "Gestão · Início").
- Números do dia: alunas ativas, aulas hoje (quantas feitas), **pulseiras para conferir** (aviso da D40, só quando há)
  e pulseiras em manutenção. Cada pulseira para conferir ganha uma faixa amarela com quem estava com ela.
- **Aula da vez**: a em andamento; senão a próxima agendada de hoje que não passou do horário; senão a próxima de outro dia.
  Mostra alunas/vagas, zona-alvo, quando termina, quem está na aula e "Abrir aula".
- **Aulas de hoje**: feita (duração real), ao vivo, vinculação aberta, abre às…, não aconteceu; selo "avulsa". Toque abre a aula.
- **Últimas a treinar**: as 4 alunas das participações mais recentes (em vez de "atualizadas por último").
- **Ranking**: Pontos / Calorias / Aulas × Semana (desde segunda) / Mês / Desde o início; só aulas finalizadas, só alunas;
  empate divide a posição. Função `gestao_ranking` (migração `20261221000016`), só para a equipe.
- A página se atualiza sozinha a cada 30 s (só com a aba visível).

### D43. "Sair" sem Server Action e recuperação depois de atualização do site
- Página aberta desde antes de um deploy guarda o código das Server Actions antigas; ao tocar em "Sair", o servidor
  novo responde "ação não encontrada" e o Next mostrava "Application error".
- "Sair" agora é um formulário HTML comum que faz POST em `/sair` (limpa a sessão e volta ao login): não depende da versão.
- `app/error.tsx`: tela "Algo deu errado" com Recarregar; se o erro for de versão antiga (ação ou arquivo JS sumido),
  recarrega sozinha uma vez.

### D44. Revisão de leiaute dos três apps
- **Aluna** (celular): botão "Vincular pulseira" sempre visível acima do menu; aba **Perfil** com "Sair"; pulseira livre
  bem diferente da em uso; respeita a área segura do iPhone.
- **Gestão**: menu recolhido abaixo de 1024 px; tabelas viram cartões no celular; aula ao vivo compacta ("Alterar" por aluna).
- **TV** (0.7.0): com 10+ alunas o card usa letras maiores, sem o mini gráfico e com a zona em duas linhas; nome repetido
  na turma ganha inicial ("Ana P."), também na pré-aula e no pódio; pulseiras livres em faixas ("41–43 · 47");
  cabeçalho sem encostar em "+ Aluna"; "não aconteceu" e rodapé mais claros.

### D45. Termo de consentimento (LGPD)
- `termos` guarda as versões publicadas (não mudam); `consentimentos` guarda aceite, revogação, pedido e execução da
  exclusão, e só recebe linhas novas, nem o servidor edita. Migração `20261221000017`.
- **Aluna**: no primeiro acesso depois da publicação, o termo abre com resumo, texto completo e a caixa **desmarcada**.
  "Agora não" adia por 7 dias naquela versão. No Perfil ela relê, vê a data, retira a autorização e pede a exclusão.
- **Versão nova** pede novo aceite de todas. **Revogar** tira das aulas ainda não iniciadas, impede nova pulseira
  (mesmo com o bloqueio desligado) e o banco descarta os batimentos dali em diante. Quem não autoriza treina sem pulseira.
- **Menor de 18**: não aceita pelo app; a equipe registra o papel com o nome do responsável. Sem data de nascimento no
  cadastro, a caixa inclui a declaração de ter 18 anos ou mais.
- **Exclusão**: ela pede (o que também revoga) e só o admin executa, na ficha. Apaga aulas, batimentos, metas, desafios,
  PAR-Q, peso, altura e FC manual. O cadastro e o histórico do termo ficam.
- **Bloqueio** ("pulseira só com o termo aceito"): começa **desligado**, só o admin liga (Gestão → Termo). É um gatilho em
  `participacoes`, então vale igual para app, gestão e TV; a TV mostra a mensagem do banco, sem precisar de versão nova.
- O rascunho do texto está em `apps/web/src/lib/termo.ts`. **Precisa de revisão jurídica**; enquanto houver
  `[PREENCHER`, o sistema não deixa publicar. O arquivamento do papel assinado é da academia.

### D46. Sem `loading.tsx`: "Salvando…" preso
- Com `loading.tsx` na rota, cerca de metade dos "Salvar" da gestão gravava os dados mas não atualizava a tela: o botão
  ficava em "Salvando…" até recarregar. Medido em 20 envios: 10 presos com o arquivo, 0 sem ele (igual no Next 15.5.0 e 15.5.31).
- Os `loading.tsx` saíram. A resposta ao toque (D37) agora é uma barra fina no topo (`components/barraNavegacao.tsx`).
- Não recolocar `Suspense` em volta do conteúdo da página: um limite fixo no layout prende igual. O custo é um aviso raro de
  hidratação do React (#418), que ele corrige sozinho: 6 a 16 em 222 páginas com o servidor sobrecarregado de propósito,
  0 em 74 em uso normal.

### D47. Perfil da aluna na gestão
- Tocar na aluna (Início, Ranking, Alunas, Pulseiras) abre o **perfil**: medidas, resultados por semana/mês/desde o início
  com a posição no ranking, gráfico da semana (pontos **ou** calorias, sem dois eixos) e histórico de aulas.
- O cadastro, a foto, o acesso ao app e o termo ficam em **Editar cadastro** (`/gestao/alunas/[id]/editar`), só para a equipe.
  Professoras e admins não têm perfil de resultados: abrem direto no cadastro.
- Tocar numa aula do histórico, ou na aluna dentro de uma aula finalizada, abre a **aula dela**: calorias, pontos, posição,
  duração real, tempo em cada zona e ranking da turma por pontos ou calorias.
- "No SlimFit Pulse desde" é a data do cadastro neste sistema, não a da matrícula na academia.
- Função `gestao_resumo_aluna` (migração `20261221000018`), com as mesmas regras do ranking da D42. PAR-Q continua de fora.

### D48. Usabilidade da TV e do app da aluna
TV (0.8.0):
- Perguntas que encerram ou apagam algo (Finalizar, Recomeçar do zero, Tirar da aula) abrem com o foco na opção segura.
  Dois OK seguidos no controle não encerram mais a aula. "Continuar" só adia o lembrete dos 10 min se a pergunta era ele.
- A borda branca do foco vem de `onFocusChanged`, não de `collectIsFocusedAsState`: pela interação, o foco pedido ao abrir a
  tela se perdia e o botão selecionado ficava sem borda.
- Letras maiores no card e no verso da aluna; "min no alvo" no lugar de "min na zona-alvo".
- Pré-aula, escolha de pulseira e resultado crescem quando há poucos itens (`LayoutTv.alturaLinha`).
- Aviso de pulseira sem aluna: números só até três; acima disso, a contagem.
- O APK 0.8.0 saiu sem o endereço do servidor. Corrigido na 0.8.1; `assembleRelease` agora falha se faltar servidor, chave
  ou assinatura no `local.properties`.

App da aluna:
- Depois de vincular, a lista fecha e aparece "Tudo certo!" com o número; Trocar e Não vou mais (com confirmação) ficam abaixo.
- Antes de abrir não há botão apagado. A contagem regressiva só aparece na última hora.
- Login com Mostrar/Ocultar senha. Senha esquecida: a recepção gera um novo link (não há e-mail de recuperação).
- Histórico com um gráfico só (Pontos/Calorias). Aula sem calorias, pontos nem minutos mostra "Sem batimentos registrados".
- Perfil mostra idade, altura, peso e FC máxima, só para leitura.

### D49. Velocidade do app da aluna
A VPS sai pela região de Boston e o banco fica em São Paulo: cada consulta leva ~165 ms, embora o
banco responda em poucos ms. Cerca de 1 em 3 leva ~570 ms no trecho Cloudflare → São Paulo, mesmo com a conexão aberta, e 3 em 4
depois de 2 minutos sem uso: isso não está no nosso controle. O que conta é o número de viagens em fila, não o peso da consulta.
- `aluna_inicio()` (migração `20261221000019`) traz a tela inicial inteira numa consulta. Roda com a RLS de quem chama e
  reaproveita as funções que já existiam. Serve à primeira carga e à atualização de 5 em 5 s.
- O cadastro de quem está logado (perfil, nome, foto) fica na memória do servidor por até 5 minutos (`lib/supabase/memoria.ts`),
  dividido entre middleware e páginas. Salvar cadastro, foto ou acesso pela gestão limpa na hora; mudar o perfil direto no banco
  pode levar até 5 minutos para valer na navegação. A RLS confere toda consulta, e as ações de `/gestao/alunas` leem o perfil de novo.
- O servidor mantém 3 conexões abertas com o Supabase (`lib/supabase/conexao.ts`), o que diminui as consultas lentas mas não acaba com elas. Vale para um contêiner só, como é hoje.
- O menu carrega Histórico e Perfil inteiros antes do toque. Quando a aula dela termina, o que foi carregado é descartado.
- Simulação com as distâncias medidas e celular em 4G: abrir o app depois de uma pausa foi de 2,6 s para 0,3 s; trocar de tela
  pelo menu, de 0,85–1,35 s para menos de 0,1 s.
- Aberto: hospedar a gestão em São Paulo, para cada consulta custar perto de 20 ms.

### D50. Sair encerra só o aparelho em que a pessoa tocou
O padrão do Supabase (`scope: 'global'`) encerra todas as sessões do login: sair no site com o login da TV derrubava a TV.
Agora `/sair` usa `scope: 'local'`. Para encerrar um aparelho perdido, remova as sessões da pessoa no painel do Supabase.

### D51. Saudação e edição do perfil pela aluna
- A tela Aula abre com a foto, "Boa tarde, Juliana!" e uma linha escolhida nesta ordem: em aula, "Sua aula é hoje às 18h" (só com pulseira
  vinculada), "Aula concluída", resumo da semana, convite para treinar. O resumo da semana (aulas finalizadas desde segunda, como na D42) vem em
  `aluna_inicio()`, sem consulta a mais. Nas outras telas, só a foto pequena no topo, que leva ao Perfil.
- A URL assinada da foto fica na memória do servidor por meia hora, para a foto não custar uma viagem por tela (D49).
- No Perfil, **Editar** muda foto, nome, altura e peso. Nascimento e sexo entram **uma vez**, se estiverem vazios. FC máxima, e-mail e
  nascimento já preenchido ficam com a equipe: o nascimento define as zonas e se o termo precisa ser em papel (D45).
- A aluna continua sem permissão de escrita em `usuarios`: a mudança passa por `aluna_salvar_perfil` e `aluna_trocar_foto`, e o bucket só
  aceita o arquivo dela. A foto é cortada e reduzida para 800 px no celular, o que também tira a localização gravada pela câmera.

### D52. Entrar com Google e pedidos de acesso
- `/auth/google` recebe a volta do Google e chama `entrar_com_google()`. E-mail igual ao de uma **aluna ativa sem login**: liga e entra.
  Sem cadastro: `/pedir-acesso` (nome, nascimento, sexo, altura, peso) e espera. Quem espera não vê nada do sistema.
- Só vale e-mail **confirmado pelo Google**: criar login com o e-mail de outra pessoa não liga ao cadastro dela.
- Professora e admin nunca ganham acesso assim. Quem da equipe já tem login pode usar o Google com o mesmo e-mail (o Supabase junta os dois).
- Gestão → Alunas → Pedidos (admin e professora): **Liberar** cria a aluna ou liga a um cadastro existente sem login; o que a equipe já
  cadastrou prevalece, e o e-mail passa a ser o do Google. **Recusar** apaga nascimento, sexo e medidas e guarda nome e e-mail, para o pedido
  não voltar. Recusa por engano: cadastrar a aluna com o mesmo e-mail.
- Com mais de uma academia, o pedido precisará dizer qual; hoje vai para a primeira.

### D53. Política de privacidade pública
`/privacidade`, sem login, exigida pelo Google para publicar o app. Texto e dados da academia em `apps/web/src/lib/privacidade.ts`;
campo sem valor (`null`) aparece destacado na página. O prazo de 30 dias após a saída é cumprido pela D55. **Precisa de revisão jurídica**, junto com o termo.

### D54. Pedir peso e altura depois do login
- Se faltar peso, altura, nascimento ou sexo, o app abre `/aluna/medidas` antes da tela Aula. Sem peso, a TV calcula com 65 kg; sem nascimento
  nem FC manual, com 35 anos. A altura não entra em cálculo.
- **Não obriga:** "Agora não" adia por 7 dias neste aparelho e deixa um lembrete na tela Aula. Peso e altura não aparecem na TV.
- Um pedido por vez: primeiro o termo. Quem não autorizou os batimentos, ou pediu a exclusão, não é perguntada.
- O que falta vem em `aluna_inicio()` (migração `20261221000021`), sem consulta a mais.

### D55. Exclusão automática 30 dias depois da saída
- A contagem começa quando a equipe desmarca **Cadastro ativo** (`usuarios.inativa_desde`, por gatilho; não se edita pela API). Reativar cancela.
  Vale só para alunas. Quem parou de vir mas continua ativa não é apagada.
- Apaga tudo: cadastro, aulas, batimentos, metas, foto, histórico do termo e login. As colegas mantêm pontos e posição. O nome e o aceite do termo
  chegaram a ficar guardados como prova; o Rodrigo decidiu apagá-los no mesmo prazo (D56, migração `20261221000023`).
- `servico_exclusoes()` roda no servidor web 1 min depois de subir e a cada 24 h (`lib/exclusaoRotina.ts`), só com a chave de serviço. Foto e login saem
  pela API do Supabase a partir de `exclusoes_restos`: o que falhar fica na lista para o dia seguinte. Quem está em aula espera.
- Gestão: data e "Apagar agora" (só admin) no cadastro inativo, prazo na aba Inativas e aviso no Início nos últimos 7 dias.
- Pedidos de acesso recusados também somem em 30 dias, com o login. O prazo está em dois lugares: `lib/exclusao.ts` e na migração `20261221000022`.
- Os backups do Supabase guardam cópias por mais alguns dias, conforme o plano contratado.

### D57. Ranking da turma e gráfico de batimentos no app da aluna
Pedido do Rodrigo, a partir das telas do Moovz (mockup aprovado). Substitui a parte da D34 que escondia as outras alunas.
- **Início:** as três últimas aulas ("3º de 9"), no lugar do cartão "Sua aula de hoje".
- **Resumo:** tamanho da turma e duração, gráfico dos próprios batimentos (o maior de cada 10 s, com a faixa da zona-alvo) e ranking por pontos ou calorias.
- **Privacidade:** só quem fez a aula vê o ranking, só depois do fim, e só primeiro nome com inicial, foto, pontos e calorias. Quem retirou a autorização
  ou pediu a exclusão aparece como "Aluna", sem foto nem números. `participacoes` continua fechada pela RLS: tudo sai de `aluna_aula_detalhe`
  (migração `20261221000024`), e as fotos são assinadas pelo servidor. O texto do termo e a política de privacidade dizem isso.
- A imagem do Instagram continua só com os dados dela.

### D58. Foto da conta Google
- Quem entra com o Google e está **sem foto** no cadastro ganha a do Google (400 px), copiada para o bucket `fotos`. Foto que já existe nunca é trocada.
  Vale para alunas e equipe, em cada entrada com o Google e quando a equipe aprova um pedido de acesso (`lib/fotoGoogle.ts`).
- O endereço vem da identidade guardada pelo Supabase, não dos metadados que a pessoa pode editar, e só o servidor de imagens do Google é aceito.
- Quem não tem foto no Google recebe a imagem com a inicial que o Google cria; não dá para distinguir. Ela troca no Perfil.

### D59. Escolher aluna pelo nome
- Pedido do Rodrigo, pensando em mais de 80 alunas. Regra única (`lib/busca.ts` na gestão, `BuscaNome.kt` na TV): cada pedaço digitado começa alguma
  palavra do nome, sem acentos nem maiúsculas; quem tem o primeiro nome assim vem antes.
- **Gestão:** campo com busca em "Adicionar aluna" e nos pedidos de acesso. Nome digitado sem escolher ninguém não é enviado. A busca da lista de
  alunas usa a mesma regra.
- **TV 0.9.0:** teclado de letras na própria tela, para o controle remoto, no lugar do filtro pela inicial. Letras que não levam a ninguém ficam apagadas.
- Com mais de 8 alunas, a TV abre com o foco na primeira letra; com menos, na primeira aluna. Quem pede o foco é o próprio botão ao ser montado
  (`Modifier.primeiroFoco`), nas duas telas de "Adicionar aluna". `EscolherAlunaTest` percorre as telas só com setas e OK.

### D60. Professora também faz aula
- Pedido do Rodrigo. Quem pode usar pulseira, entrar no ranking e ter histórico passa a ser `usuarios.treina` ("Faz aula com pulseira" no cadastro),
  e não o perfil. Aluna sempre; professora vem marcada; admin que já existia, só se marcar; o login da TV fica de fora para não aparecer nas listas.
- A equipe continua entrando na gestão e tem "Meu treino" no menu, que abre o mesmo app da aluna, com "← Gestão" no topo. O termo vale igual.
- Continuam só para o perfil aluna: a exclusão automática 30 dias depois de inativar e a ligação do Google a um cadastro sem login.
- TV 0.9.1: a lista de "Adicionar aluna" inclui a equipe que treina.

### D61. Link de acesso com confirmação
- Problema visto em produção: quem abrisse o link entrava na conta. Agora o link pede a data de nascimento e os 4 últimos números do celular
  (`usuarios.celular`, novo no cadastro), sem mostrar o nome nem dizer qual dado errou. Cinco erros bloqueiam o link.
- O link leva um código nosso; `links_acesso` guarda só o resumo dele, um por pessoa, por 24 horas. O token do Supabase nasce e é gasto no
  servidor, depois da conferência: não circula, então não há como pular a etapa. O login também só é criado nessa hora.
- Vale para aluna, professora e admin. Sem e-mail, nascimento ou celular no cadastro, a gestão não gera o link.
- Limite conhecido: não protege contra quem sabe os dois dados. Entrar com o Google é mais seguro e continua sendo o caminho preferido.

### D62. Desvincular o sensor de um número
- Antes só dava apagando o campo "ID Bluetooth" na gestão. Agora há um botão na gestão (tela da pulseira, só admin) e na TV
  (Teste de sinal, com a pulseira escolhida; o primeiro toque pergunta, o segundo confirma). TV 0.9.2.
- A pulseira volta a "sem ID" e o sensor pode ir para outro número. O histórico das aulas não muda.
- Bloqueado enquanto a pulseira está numa aula em andamento: a aluna perderia os batimentos no meio da aula.

### D63. TV com menu, tela Pulseiras e resultado em cards
- Pedido do Rodrigo, a partir de fotos do app que a academia usa hoje; mockups aprovados. TV 0.10.0.
- **Início:** menu à esquerda (Início, Pulseiras, Configurações), relógio grande, a aula da vez com mais espaço e "Aulas de hoje" em uma faixa
  embaixo, com todas as aulas do dia (antes, três de cada lado). A tela Menu acabou: atualização, simulador e aula de teste foram para Configurações.
- **Pulseiras:** no lugar do Teste de sinal. Mostra todos os números, não só os ligados, e quem usa cada um na aula da vez. Sensor sem número
  aparece sozinho como "Nova". O batimento só ganha cor de zona quando a pulseira está com uma aluna: sem a FC máxima dela não há zona.
- **Resultado:** cards depois do pódio (que fica 12 s) e nas aulas já feitas. A posição oficial continua por pontos, igual ao app e ao banco;
  "Calorias" só reordena na TV e volta para Pontos ao reabrir. As barras de todas usam a mesma escala, para comparar.
- A aula ao vivo segue em tela cheia, sem menu. "Espelhar aula" só entra no menu quando o modo espelho existir.
- **Foco do controle:** a prancheta monta o conteúdo depois de medir a tela, e o foco pedido fora dela se perdia. O pedido agora fica dentro,
  em todas as telas. `TelasNovasTest` percorre as telas novas só com setas e OK.

### D64. TV espelho pela internet
- Pedido do Rodrigo: a mesma aula em outra TV. Cada TV é **principal** (uma por sala, garantido no banco) ou **espelho**, em Gestão → App da TV.
  Pela internet, e não pela rede local: funciona em qualquer rede e aproveita login, RLS e servidor que já existem.
- A principal publica um retrato da aula a cada 2 s (`tv_espelho_publicar`), só com aula real na tela e uma espelho com sinal nos últimos 90 s.
  Sem espelho, só pergunta a cada 15 s. A espelho lê a cada 2 s na aula e a cada 5 s fora dela (`tv_espelho_ler`). São dados, não vídeo: uns 4 KB com 9 alunas.
- O retrato substitui o anterior e é apagado quando a aula sai da tela da principal, ou na leitura depois de 10 min sem atualização. Não leva idade,
  recorde nem dados da pulseira (mudou na D69). `espelhos` é fechada: só as duas funções leem e gravam, e só para a equipe da mesma academia.
- A espelho não usa Bluetooth, não retoma nem inicia aula e não grava batimentos. Sem retrato novo por 12 s, apaga os batimentos (parados
  pareceriam atuais), para o cronômetro e avisa; pontos e calorias ficam. A idade do retrato vem do relógio do servidor.
- Pulseira ligada sem aluna e verso do card ficam só na principal. O simulador e a aula de teste não são espelhados.
- Escolher uma principal que deu sinal há menos de 90 s em outro aparelho pede confirmação: duas disputariam as pulseiras.
- "Espelhar aula" não virou item do menu (D63): a escolha é feita uma vez, em Configurações → Qual TV é esta. TV 0.11.0, migração `20261221000027`.

### D65. Resultado da aula ocupa a tela toda
- Pedido do Rodrigo, com foto de uma aula de 2 alunas: sobrava mais da metade da tela. Muda a D63, que mantinha sempre três colunas. TV 0.11.1.
- Uma aluna: card único grande. Duas ou três: lado a lado, em pé, com foto grande. Quatro ou mais: filas com menos alunas em cima
  (5 = 2 + 3, 10 = 3 + 3 + 4), então não sobra buraco e as primeiras colocadas nunca ficam menores que as outras.
- O desenho do card (em pé, com cabeçalho ou deitado) sai da forma do espaço, não do número de alunas. Vale também na espelho e nas aulas já feitas.

### D66. Sensor próprio da aluna
- Pedido do Rodrigo: algumas alunas já têm cinta ou braçadeira. O sensor é uma pulseira com dona (`pulseiras.dona_id`), de número fixo, o menor
  livre de 100 a 999. Só ela usa (gatilho no banco) e as outras alunas não veem. Sai junto quando os dados dela são apagados.
- **Cadastro uma vez, no celular:** Perfil → Meu sensor, no studio, com a TV ligada. Quem ouve é a TV: o navegador do iPhone não tem Bluetooth e o
  Android esconde o ID. A TV manda os sensores sem cadastro no sinal de vida (`sensores_vistos`, fechada, some em minutos) e a aluna escolhe.
- Se ela não conseguir, a professora faz pela TV: Pulseiras → Nova → Dar um número → É de uma aluna.
- Escolher o sensor errado é possível: a lista só tem o nome e, nos repetidos, o fim do ID. A tela avisa, e dá para trocar ou tirar.
- Na aula, "Meu sensor" vem antes das pulseiras do studio, que continuam disponíveis para o dia em que ela esquecer o dela.
- **Prioridade nas conexões da TV** (`ConexoesBle`): são 9, e antes valia a ordem de chegada. Agora aluna da aula > cadastrado > desconhecido;
  cheio, só sai quem tem prioridade menor. O limite continua 9 até testar mais na TV box.
- Sensor que troca de endereço Bluetooth sozinho precisa ser escolhido de novo. Só Bluetooth: ANT+ não está implementado.
- As vagas da aula avulsa contam só as pulseiras do studio. TV 0.12.0, migração `20261221000028`.

### D67. Caminho do controle no Início da TV
- Relato do Rodrigo no Chromecast: com a aula da vez ainda sem alunas, não dava para chegar em "Aula avulsa". O Android escolhe o próximo botão pela
  distância, e a seta para cima, a partir de "Adicionar aluna", caía no menu. Sem aula da vez, a seta para baixo tinha o mesmo defeito.
- O caminho agora é dito na tela: menu → botão principal da aula → (cards das alunas) → botões do topo, e a volta. `TelasNovasTest` percorre
  esses estados só com as setas. TV 0.12.1.

### D68. Busca de pulseiras no Chromecast
- No Chromecast com Google TV do Rodrigo, com permissão e Bluetooth ligados, nenhuma pulseira aparecia; no celular, as mesmas apareciam. A causa
  ainda não está confirmada. Várias unidades usam Chromecast, então ele precisa funcionar também como principal.
- **Duas formas de busca** (`RodizioBusca`): a ampla de sempre e uma dirigida, com filtro de monitor cardíaco e dos IDs cadastrados. Só reveza, a cada
  20 s, enquanto a ampla não trouxer pulseira; onde ela já funciona, nada muda. Se só a dirigida servir, fica nela.
- Pulseira já conectada pelo próprio aparelho (pareada nas configurações dele) não anuncia: o app passa a usar essa conexão.
- Se a leitura dos serviços da pulseira falhar, tenta de novo. Antes ela era descartada como se não medisse batimentos.
- **Diagnóstico** em Pulseiras: quantos aparelhos Bluetooth o rádio ouve, qual busca, falhas ao conectar e o modelo. Zero por 45 s mostra um aviso.

### D69. Card virado aparece na espelho
- Pedido do Rodrigo; muda a D64. O retrato leva qual card está virado e só os dados do lado mostrado, só enquanto ele estiver virado, e é publicado
  na hora. Sem contato com a principal, o card desvira. As duas TVs precisam da 0.12.2.

### D70. A aula continua com outro app na tela
- Pedido do Rodrigo: tablet que também toca música como principal, espelhando em outra TV. O Android congelava o app fora da tela.
- Com aula real em andamento, `ServicoAula` (serviço em primeiro plano, com o aviso "Aula em andamento") mantém batimentos, gravação e espelho.
  Vale só durante a aula e só na principal; iniciar e finalizar continuam pela tela. Fechar o app pela lista de recentes ainda para a medição; ao
  abrir de novo, ele retoma a aula sozinho.
- TV 0.12.2.

### D71. Sinal fraco no Chromecast
- Causa da D68 confirmada em teste do Rodrigo: com as pulseiras atrás da TV, ao lado do Chromecast, funcionou; do sofá, não. É sinal, não
  incompatibilidade. Os registros já mostravam as pulseiras aparecendo e sumindo nele.
- **Pedido de conexão aberto**: pulseira com número, já ouvida e sem conexão, fica com um pedido no Android (autoConnect), que conecta no primeiro
  anúncio que chegar. Só usa os lugares livres. Endereço cadastrado é reconhecido mesmo se o anúncio chegar sem nome.
- O **revezamento** da D68 agora só acontece se a busca ampla não ouvir nada: com o rádio bom, trocar de busca podia perder anúncio fraco.
- Pulseiras mostra o sinal da melhor pulseira em dBm e avisa quando até ela chega fraca (abaixo de -82), com o que fazer.
- O app não compensa sinal bloqueado: Chromecast como principal precisa sair de trás da TV. TV 0.12.3.

### D72. A TV trabalha sem internet
- Aprovado pelo Rodrigo, que pediu também para ligar a TV e vincular alunas sem internet.
- **Cópia na TV** (`CopiaTv`, `tv_copia`): aulas dos próximos 3 dias com as alunas, cadastro de quem treina, pulseiras e tipos de aula, renovada a cada
  5 min com internet. Fica no armazenamento privado do app, fora do backup, e é apagada ao sair do login. As fotos não vão: sem internet, iniciais.
- **Quem manda**: com internet, o banco. Sem internet, ou enquanto houver mudança por enviar, a cópia. As mudanças vão em ordem pela `FilaOffline`.
- **Vincular sem internet** é na TV, pela professora, com as mesmas regras (termo, vagas, pulseira livre, sensor próprio). O id da participação nasce
  na TV e o banco o adota (`tv_vincular`). Se a aluna se vinculou pelo celular nesse meio tempo, vale a pulseira usada na sala. Quem só reservou a
  mesma pulseira e não tem batimentos sai.
- Se o banco recusar um vínculo depois (termo revogado, por exemplo), a TV avisa e só os dados daquela aluna são descartados.
- Aula avulsa também. Retomar/recomeçar aula finalizada e ver resultado continuam precisando de internet.
- Aulas feitas até 7 dias antes são aceitas (eram 6 h). **Relógio**: TV sem bateria pode voltar no tempo ao religar sem internet; se a hora for anterior
  à última cópia, a TV não deixa iniciar e pede para acertar a hora.
- Primeira configuração, aluna nova e TV espelho precisam de internet. TV 0.13.0, migração `20261221000029`.

### D73. Quedas curtas completadas e relatório de sinal
- Muda a D4/D5: queda de até 1 min é completada quando o sinal volta, em linha reta entre o batimento de antes e o de depois. Acima disso continua sem
  contar, para não inventar treino. Os segundos estimados aparecem no verso do card e no relatório; não viram batimentos gravados nem pico ou média.
- **Sinal das pulseiras** na tela da aula finalizada (gestão): % do tempo com sinal, quedas, tempo sem sinal e força (dBm). Na página da pulseira, o
  resumo de 30 dias. Conta do primeiro sinal em diante; o silêncio até o fim da aula aparece separado ("parou x min antes do fim").
- `participacoes.sinal` fica nula nas aulas feitas com TV anterior à 0.13.0.

## Rodada de testes (dezembro de 2026)

Plano aprovado pelo Rodrigo. As regras do banco e da TV têm teste automático; as telas foram conferidas no navegador, com dados fictícios. Migrações `20261221000030` a `32`, TV 0.13.1.

### D74. Quem pode o quê
- **Login da equipe**: a professora edita alunas, não professoras nem o admin. Antes, ela conseguia trocar o e-mail de login do admin pela ficha.
- **Fotos**: a aluna lê só a própria no armazenamento; a equipe lê todas. O ranking (D59) não mostra foto de colega que retirou o termo.
- **Pulseiras**: professora e TV gravam só sensor, bateria e último sinal; número, situação e dona são do admin.
- **Aula finalizada**: só o admin apaga participações.
- `/login?volta=` só leva para páginas daqui.

### D75. O resultado da aula não se perde
- **Muda a D24**: ao salvar um horário, as aulas sem alunas mudam **no lugar**, com o mesmo id, inclusive a de hoje que ainda não aconteceu. Antes eram
  apagadas e recriadas, e a TV sem internet ficava com uma aula que não existia mais. Se mesmo assim o banco não a tiver, a TV a cria de novo como avulsa.
- **Aula esquecida aberta**: fecha sozinha, no fim previsto, quando a seguinte começa. Uma hora depois do fim, a gestão avisa no Início e mostra "Encerrar
  aula". Os totais que a TV mandar depois entram do mesmo jeito.
- O banco aceita o fim de aula sem o início, com relógio adiantado (vale a hora do banco) e de aluna que saiu e entrou de novo (acha por `usuario_id`).
- **Fila da TV**: só a recusa de uma regra descarta um envio; login vencido e servidor fora do ar (5xx) esperam. O arquivo cresce por linhas, e os
  batimentos vão em lotes de até 500.
- Servidor fora do ar vale como sem internet: a TV usa a cópia (D72).
- Durante a aula, a hora anda por um relógio que não muda quando a TV acerta o dela (`RelogioAula`).
- Outro sensor no mesmo número, ou duas alunas que trocam de pulseira entre si, mantêm os totais.
- Fim recusado pelo banco: a aula volta à tela com os totais.
- Pulseira conectada e muda por 30 s é solta e reconecta. Isto só foi testado sem pulseira de verdade.

### D76. Privacidade
- Menor de idade: o aceite pelo app não basta; vale o papel assinado pelo responsável, registrado na gestão.
- Termo retirado no meio da aula: ela não troca de pulseira, e os totais dela não são gravados.
- Autorizar de novo cancela o pedido de exclusão em aberto. A exclusão de dados apaga também o sensor próprio.
- O app da aluna guarda no aparelho só arquivos públicos; sem internet, mostra uma página de aviso.

### D77. Presença é ter batimentos
- "Aulas feitas" (Início, rankings, perfil, card da TV) e "x de y" da turma contam quem teve batimentos. Estar na lista, sozinho, não conta.
- Nascimento: idade mínima de 5 anos, para pegar o ano digitado errado. A idade vira no fuso da academia.

### D78. Permissões conferidas uma vez por consulta
- As regras de acesso das tabelas grandes, e as telas da aluna, calculam quem está logado uma vez por consulta, e não por linha
  (`(select app.academia_da_equipe())`). Com dois anos de aulas simulados, o ranking caiu de 2,9 s para 13 ms, e a lista de pulseiras de 5 s para 50 ms.

### D79. Aula esquecida aberta não segura a sala
- **Muda a D75**: uma hora depois do fim previsto, a aula aberta deixa de ser a da vez e de prender pulseiras, na TV e no app, antes mesmo de a seguinte começar.
- Aluna vinculada sem internet numa aula já finalizada (até 7 dias) ainda entra e recebe os pontos. Quem já tem resultado não muda.

### D80. Gravações ao mesmo tempo e proteções
- Salvar um horário e iniciar ou finalizar a aula travam a linha antes de conferir: a reserva feita no mesmo segundo não se perde.
- Aceite pelo app de quem era menor na época não vale: falta o papel do responsável ou, depois dos 18, um novo aceite dela.
- Só o admin mexe em aula finalizada, também pela API. O admin não desativa a si mesmo.

### D81. Cancelar aulas (feriado ou folga)
- Situação nova, `cancelada`: a aula some da TV e do app, as reservas saem, e gerar o calendário não a recria. O admin pode restaurar.
- Se a TV estava sem internet e deu a aula assim mesmo, vale a aula.
- A gestão avisa quando faltam 14 dias ou menos de calendário. Sem internet, os formulários avisam e guardam o que foi digitado.

### D82. TV 0.13.2
- **Muda a D75**: a fila só descarta um envio com um código de erro do Postgres. Projeto suspenso, bloqueio no caminho e função que falta durante uma
  atualização do banco esperam, e a TV segue pela cópia.
- **Hora**: a TV lê a hora do servidor em cada resposta. Se a dela está mais de 2 minutos errada, vale a do servidor. Aula que começou "no futuro" não é retomada.
- O motor reconhece a aluna pelo cadastro, e não pela participação: sair e entrar pelo celular mantém os totais. A cada vínculo, a turma toda é conferida.
- Fim recusado e "Retomar": os totais da TV só são apagados se o banco tiver os dele, ou ao recomeçar do zero.
- A aula na tela fica na cópia, mesmo encerrada pela gestão.
- Se faltou luz no meio e a TV só voltou mais de uma hora depois do fim, ela envia o que tinha contado. Um fim atrasado não troca um resultado mais completo.
- Memória cheia: a próxima gravação refaz o arquivo da fila inteiro.

### D83. Limite de batimentos por aluna
- Admin ou professora preenche na gestão (80 a 220). Fica em tabela própria, `limites_bpm`: a aluna lê o próprio cadastro pela API, e este dado é só da equipe.
- O motivo nunca é gravado nem aparece na TV. A exclusão dos dados leva o limite.
- Aviso "Baixe para 135" depois de 5 s acima; some após 10 s de volta. Nada cobre este aviso.
- A TV nunca pede para ela subir: dentro do limite, o card diz "No seu ritmo". Mudar o limite na gestão vale no meio da aula.

### D84. Desafio do dia, meta da turma, "Todas no alvo" e reta final
- Desafio: 40% da duração na zona-alvo (20 min em 50).
- Meta: soma da média recente de cada aluna (últimas 10 aulas do mesmo tipo) + 5%. Aluna nova conta com a média das colegas. Ninguém tem histórico: sem barra.
- "Todas no alvo": todas juntas por 10 s, no máximo uma vez a cada 10 min, 4 s na tela.
- Reta final: últimos 5 min, contados do início real.

### D85. Conquistas no fim da aula
- Uma por aluna fora do pódio, só com dados reais (recorde, melhor do mês, semanas seguidas, minutos no alvo).
- Com até três alunas, todas no pódio, a lista dá lugar aos totais da turma.

### D86. Quem costuma vir
- Em "De quem é?", vem primeiro quem mais fez aula naquele horário nas últimas 4 semanas. Turma nova: ordem alfabética. Vai na cópia, então vale sem internet.

### D87. Visual novo da TV
- **Muda a D17** no desenho do card: o bpm é o maior número, e só quem está no alvo, acima dele ou do limite acende o card inteiro. Calorias, minutos no
  alvo e o mini gráfico foram para o verso. Pontos, zonas e posições fixas não mudaram.
- Fonte Archivo (licença OFL, em `assets/licencas`), dentro do APK. A TV ignora o tamanho de letra do aparelho: as medidas são da prancheta.
- As animações só movem, giram ou mudam a opacidade do que já está desenhado. Com as animações desligadas nas opções do Android, a TV fica parada.
- O contorno do controle some depois de 8 s na aula. A primeira tecla só o mostra de novo.
- O espelho usa as mesmas telas: as duas TVs precisam da mesma versão.

### D88. O dia, a chegada e a vinculação pela pulseira
- **Muda a D63**: sai o menu lateral. Três botões no topo: Aula avulsa, Pulseiras e Configurações.
- Fora do horário, a TV mostra o dia. Quando a vinculação abre, a chegada, com um lugar por pulseira. Dá para trocar entre as duas.
- Pulseira que liga chama o foco: OK pergunta "De quem é?". O sensor próprio já sabe a dona e entra com um OK.
- Quem está em outro botão não perde o foco quando uma pulseira liga.
- "Oi, Fulana!" fica 3,5 s. Não aparece durante a aula nem ao trocar de pulseira.

### D89. TV 0.14.1: quem está por cima fica com o controle
- Relato no Chromecast: com "Finalizar a aula?" aberto, as setas andavam pelos cards de trás. O mesmo acontecia com o "Pular", no fim da aula.
- Enquanto a pergunta, a largada ou a apresentação do fim cobre a aula, nada por trás recebe o controle. Ao fechar, ele volta para o botão do topo.

### D90. TV 0.15.0: quem passa do limite cresce na tela
- **Completa a D83.** Só para quem tem limite de bpm. Ao entrar o aviso, o card dela cresce (3 vezes numa turma de nove) e os outros diminuem. Nada apaga nem perde a cor: as outras também precisam de atenção (pedido do Rodrigo).
- Até três ao mesmo tempo crescem. Com mais (ou três em turma de até cinco) não sobra tela: fica a grade normal, com o contorno branco pulsando em cada uma.
- Faltando 5 bpm para o limite, contorno amarelo e "Perto do limite"; some 8 bpm abaixo, para não piscar. Já baixando, "Isso, continue" no lugar de "Baixe para 135".
- Cada card vai para a vaga mais próxima de onde estava e volta ao lugar no fim (`LayoutTv.lugares`). O controle continua no mesmo card.
- O movimento só desliza e estica o card já montado no tamanho novo, para não pesar no Chromecast. O espelho faz igual (`perto` no retrato).

### D91. TV 0.15.1: todas as pulseiras na chegada, e "sem sensor" às claras
- Relato: 13 pulseiras cadastradas, a TV mostrava só 9, o número de vagas. Enquanto há vaga, todas as livres aparecem; o limite da turma continua valendo na hora de adicionar.
- Pulseira livre sem sensor vinculado diz "sem sensor". Na aula, o card dela diz "Sem sensor, vincule em Pulseiras" em vez de "Sem sinal, chegue perto da TV", que mandava procurar no lugar errado.
- A foto não fica mais apagada quando falta sinal: parecia foto ruim. O contorno tracejado e o texto já avisam.

### D92. TV 0.15.2: muitas pulseiras ligadas ao mesmo tempo
- Relato na sala: com 9 pulseiras ligadas, 6 conectaram; a 41, a 42 e a 44 ficaram "desligada" depois de vinculadas. O Moovz, na mesma TV box e por
  Bluetooth, lia 10 juntas: não é limite da box.
- Causa provável, pelo código (falta confirmar na sala): se a pulseira conectava e a lista de serviços vinha sem o batimento, o app a deixava de lado
  para sempre e a escondia, mesmo ligada e com número. Isso acontece quando várias conexões abrem no mesmo instante, que era o que o app fazia.
- **Uma conexão por vez** (`FilaConexoes`), primeiro quem está na aula. Sem resposta em 15 s, passa a vez. Quem falha espera 3, 6 e 12 s.
- Pulseira com número, ou que anuncia batimentos, nunca é descartada; o app apaga a lista guardada pelo Android e tenta de novo. A desconhecida fica de
  lado por 2 min depois de 3 respostas sem batimentos.
- Conectada, a pulseira passa ao ritmo econômico do Bluetooth: sobra rádio para as outras.
- Limite de conexões de 9 para 12. Se o aparelho aguentar menos, a aluna da aula que falhar duas vezes toma o lugar de uma pulseira sem uso.
- Pulseiras mostra "Está ligada, mas ainda não conectou", com as tentativas e o motivo, e o diagnóstico do rádio em duas linhas.

### D93. TV 0.15.3: limite de 6 conexões na TV box, e teste de leitura sem conectar
- Medido na sala com a 0.15.2 (Box R Lite 4K, Android 14): só 6 pulseiras conectam por vez; as outras falham com o código 133. Desligada uma, a próxima
  entra. A D92 supunha que não havia limite: errado. O descarte definitivo existia e foi corrigido, mas não era a única causa.
- O Moovz lia 10 na mesma box; não sabemos como. Hipótese a testar: a pulseira transmite o batimento no próprio anúncio Bluetooth.
- **Pulseiras → número livre → Testar sem conectar**: solta a pulseira e mostra, em decimal, o que ela transmite, com o batimento de outra pulseira
  conectada para comparar e o palpite da posição. Volta ao normal ao sair da tela ou em 5 min. Não aparece para pulseira em uso na aula.
- Se o batimento estiver lá, a TV passa a ler sem conectar. Se não, as opções são rodízio de conexões e o pendrive ANT+; aguardam o resultado.

### D94. TV 0.15.4 e 0.15.5: batimento lido do anúncio da HW807, sem conexão
- Resultado da D93 na sala: a 44 transmite `FF: 0 0 18 0 59 88` e, 9 s depois, `59 89`. O 59 é a bateria dela; o último número anda como batimento. O
  painel disse "nenhum valor acompanha" porque só aceitava 6 bpm de diferença para a outra pulseira; duas no mesmo braço chegaram a marcar 78 e 90.
- `AnuncioBatimento`: com nome COOSPO e exatamente esse formato, a TV lê o anúncio e nem conecta. Sem limite de pulseiras e sem o erro 133. Outro modelo
  (HW9, Polar) ou formato diferente segue pela conexão, como antes.
- Falta confirmar na sala com batimento alto, comparando com outro medidor, antes de valer em aula.
- O card não mostra número de série e firmware das lidas assim. Com a tela do aparelho apagada o Android pode parar a busca; a TV mantém a tela ligada.
- O rodízio e o ANT+ deixam de ser necessários para as HW807.
- **0.15.5**: na 0.15.4 só a 44 foi lida assim, porque o formato exigia o terceiro byte dela. Na sala: 43 `0 0 58 0 33 78`, 40 `0 0 0 0 65 84`, 46
  `0 0 18 0 50 83`; a bateria confere nas três. Valem os dois últimos bytes; o terceiro e o quarto são ignorados. Só para o nome HW807.
- A TV ouve uma pulseira por 3 s antes de tentar conectar, e larga a tentativa se o anúncio passar a trazer o batimento.
- Pulseira livre fora do braço aparece como "fora do braço", sem cor de problema.
- Na chegada, "A pulseira ligou, de quem é?" só chama para pulseira no braço.
