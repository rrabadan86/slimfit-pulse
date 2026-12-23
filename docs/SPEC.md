# Especificação — Sistema de Frequencímetro SlimFit

Dec 8, 2026 · @Rodrigo

## Visão geral

O sistema substitui o Moovz na SlimFit Setor Bueno (Goiânia) e mostra, numa TV da sala, a zona de frequência cardíaca de cada aluna durante a aula. A primeira versão precisa cobrir tudo o que o Moovz faz hoje antes de o contrato ser cancelado.

- **Uso:** só a SlimFit, mas com o banco preparado para várias academias (`academia_id` em todas as tabelas).
- **Sala:** 1 sala, 1 TV, turmas de até 9 alunas, vários horários por dia.
- **Tipos de aula:** SlimFit e Circuito, cada um com a sua zona-alvo e a sua pontuação.
- **Primeira versão inclui:** aula ao vivo na TV, app da aluna, gestão completa, rankings e desafios.
- **Mockup das telas:** [Mockup do sistema de frequencímetro SlimFit](https://claude.ai/artifact/1PKpKfkTKL4bwzTabNAaLY).

## Arquitetura

Três peças de software: o app Android da TV, o web app (gestão e aluna) e o Supabase no meio. A integração com o EVO passa pelo PainelSF, que já existe.

*Diagram: A TV box recebe as pulseiras e o Supabase liga todas as partes (arquitetura · 6 partes)*

A TV continua a aula sem internet e sincroniza depois; o web app nunca fala direto com as pulseiras.

## Hardware e receptor

O receptor aceita Bluetooth e ANT+, escolhidos na configuração da TV. Para a sala grande, ANT+ com dois pendrives em extensores é o caminho preferido.

| Item | Situação |
| --- | --- |
| Pulseiras Coospo HW807 | 10 unidades, compradas pela academia, números 40 a 49 |
| Pulseiras Coospo HW9 | 3 unidades compradas (reserva), números 50 a 52 |
| TV box Intelbras | Android com Play Store e USB; hoje recebe as pulseiras por Bluetooth, sem pendrive |
| Pendrive ANT+ Coospo RC401 | Comprado; segundo pendrive recomendado |
| Extensores USB | Até 5 m passivo; acima disso, extensor ativo |

- **Receptor plugável:** uma interface única com três implementações: Bluetooth (perfil padrão Heart Rate, 0x180D), ANT+ pelo ANT Radio Service e ANT+ direto pelo USB (necessário para dois pendrives).
- **Vários pontos de coleta:** com ANT+, todos os receptores escutam todas as pulseiras; o app junta as leituras pelo ID da pulseira e usa a mais recente.
- **Cadastro:** a pulseira é ligada perto da TV, o sistema detecta o ID interno e a gestão atribui um número. O número vai numa etiqueta resistente a suor ou gravação a laser.
- **App da TV:** APK instalado direto na TV box, sem Play Store, com atualização automática pelo servidor e início junto com o aparelho (modo quiosque).

## Telas

São três frentes: a TV da sala, o app da aluna e a gestão. O visual segue o mockup: fundo escuro e o rosa da SlimFit.

### TV da sala

1. **Antes da aula** (D88)**:** fora do horário, o dia com as aulas. Com a vinculação aberta, a chegada: contagem, desafio do dia, um lugar por pulseira com foto e número, e Iniciar aula.
2. **Aula ao vivo** (D83, D84, D87)**:**
   - Cada aluna fica sempre na mesma posição, por ordem de pulseira.
   - Batimentos como maior número do card, com o medidor em volta da foto, % da FC máxima, pontos e uma frase curta.
   - Card inteiro na cor da zona só para quem está na zona-alvo ou acima dela.
   - Aluna com limite de bpm: contorno amarelo chegando perto; passando dele, o card dela cresce e os outros diminuem, sem perder a cor (D90). Nunca um pedido para subir.
   - Calorias, minutos na zona-alvo e mini gráfico no verso do card. Bateria e sinal só quando há problema.
   - Meta da turma no topo, "Todas no alvo", reta final nos últimos 5 min; cronômetro e botão Finalizar.
   - Layout se adapta de 1 a 9 alunas ou mais.
3. **Fim da aula:** apresentação automática, sem controle: totais da turma → "Quem sobe hoje?" → 3º, 2º e 1º lugar com foto grande e confete → pódio final com uma conquista de cada aluna (D85).
4. **Configurações:** tipo de receptor (Bluetooth, ANT+ ou ambos), teste de sinal, rede, espelhar aula em outra TV.

### App da aluna (web app instalável)

1. **Vincular pulseira:** mostra a aula da vez e a grade de pulseiras (livre, em uso, selecionada).
2. **Vinculação fechada:** aula trancada com horário de abertura e contagem regressiva; aviso de aula em andamento.
3. **Resumo da aula:** posição, calorias, pontos, minutos ativos, tempo em cada zona, meta semanal e sequência; card para compartilhar no Instagram.
4. **Histórico:** aulas anteriores e gráfico semanal de calorias e pontos.

### Gestão

- **Alunas:** cadastro com foto, data de nascimento, peso, altura, sexo, FC máxima e PAR-Q.
- **Horários:** dias, horário, duração, vagas e tipo de aula.
- **Tipos de aula:** zona-alvo e pontos por minuto em cada zona.
- **Pulseiras:** número, modelo, ID, bateria, último sinal, última aluna, status; cadastro por detecção.
- **Rankings e desafios:** geral (calorias, pontos, check-ins), metas pessoais e desafios por equipe.
- **Equipamento:** TV online, versão do app, última sincronização, histórico de quedas por pulseira.

## Regras de negócio

A professora só inicia e finaliza a aula; todo o resto acontece sozinho.

### Vinculação

1. A aluna só vincula a pulseira à aula da vez, pelo próprio app.
2. Aula da vez = a que está acontecendo agora; se nenhuma estiver, a próxima, a partir de 15 min antes do início.
3. Enquanto houver aula em andamento, a próxima não abre, mesmo faltando menos de 15 min (confirmado, D28).
4. Pulseira em uso numa aula não aparece para outra aluna.
5. Pulseira em manutenção não aparece no app.

### Aula

- Início e fim manuais, pela professora. Se a aula passar 10 min do horário previsto, a TV pergunta "Finalizar aula?", sem finalizar sozinha.
- A zona-alvo vem do tipo de aula cadastrado no horário.
- Pulseira ligada perto da TV sem aluna vinculada → aviso na TV: "Pulseira 47 ligada sem aluna".

### Zonas, pontos e calorias

| Zona | Nome | % da FC máxima | Cor |
| --- | --- | --- | --- |
| Z1 | Muito leve | 50–60% | Cinza claro |
| Z2 | Leve | 60–70% | Azul |
| Z3 | Moderada | 70–80% | Verde |
| Z4 | Intensa | 80–90% | Laranja |
| Z5 | Máxima | 90–100% | Vermelho intenso |

- **FC máxima:** calculada pela idade, com ajuste manual na gestão.
- **Pontos:** por minuto em cada zona, com tabela própria por tipo de aula (valores a definir). Sem sinal, não conta ponto.
- **Calorias:** fórmula de Keytel (frequência cardíaca, idade, peso e sexo).
- **Minutos ativos:** tempo acima de 60% da FC máxima.

### Dados limpos e segurança

- Descartar saltos impossíveis de batimento (ex.: 90 → 190 bpm em 1 s).
- Em quedas de até \~10 s, manter o último valor sem piscar o card.
- Aluna acima de 95% da FC máxima por mais de 2 min → card marcado para a professora.
- Se a internet cair, a TV continua a aula e sincroniza depois.

### Integração com o PainelSF

- O PainelSF busca contratos e frequência na API do EVO.
- A meta semanal da aluna vem da frequência do contrato (ex.: 3x por semana).
- Cada aula com pulseira gera presença enviada ao PainelSF; alerta de evasão e PAR-Q continuam lá.

## Modelo de dados

Todas as tabelas levam `academia_id` e têm políticas de acesso (RLS) por perfil: admin, coach e aluna.

| Tabela | Campos principais |
| --- | --- |
| academias | id, nome, configurações |
| salas | id, academia\_id, nome |
| usuarios | id, academia\_id, perfil, nome, foto\_url, nascimento, sexo, peso\_kg, altura\_cm, fc\_max, fc\_max\_manual, evo\_id |
| parq | id, usuario\_id, data, resultado, validade |
| tipos\_aula | id, nome, zona\_alvo, pontos\_por\_zona (Z1–Z5) |
| grades | id, sala\_id, tipo\_aula\_id, dias\_semana, hora\_inicio, duracao\_min, vagas |
| aulas | id, grade\_id, data, status (agendada, em\_andamento, finalizada), iniciada\_em, finalizada\_em |
| pulseiras | id, numero, modelo, ant\_id, ble\_id, status (ativa, manutencao), bateria, ultimo\_sinal |
| participacoes | id, aula\_id, usuario\_id, pulseira\_id, vinculada\_em, pontos, calorias, min\_zona (Z1–Z5), min\_alvo, min\_ativos, posicao |
| leituras\_fc | participacao\_id, ts, bpm, fonte (receptor) |
| receptores | id, sala\_id, tipo (ble, ant), nome, online, versao\_app, ultima\_sync |
| desafios / metas | id, tipo, período, regras, participantes |

- `leituras_fc` cresce rápido: gravar a cada 5 s e agregar ao fim da aula em `participacoes`.
- Uma pulseira só pode estar em uma participação de aula `em_andamento` por vez (restrição no banco).

## Fases e pontos em aberto

O Moovz só é cancelado depois do piloto em paralelo (fase 5).

1. **Teste de hardware:** HW807 e HW9 no nRF Connect, pendrive ANT+ na TV box, alcance nos cantos da sala.
2. **Base:** projeto, banco, login, gestão de alunas, PAR-Q, tipos de aula, horários e pulseiras.
3. **Aula ao vivo:** app Android da TV com receptor plugável (simulador primeiro), tela ao vivo, pódio, modo offline.
4. **App da aluna:** vinculação com as regras, resumo, histórico, compartilhamento.
5. **Rankings, desafios e integração PainelSF;** piloto de algumas semanas junto com o Moovz.

### Pontos em aberto

- [x] Confirmar a regra 3 da vinculação (próxima aula trancada enquanto outra está em andamento): confirmada, D28.
- [ ] Definir zona-alvo e pontos por zona de cada tipo de aula.
- [ ] Ver em Configurações → ANT+ e Múltiplos pontos de coleta como o Moovz está configurado.
- [ ] Pedir ao Moovz a exportação do histórico das alunas (pontos, aulas, PAR-Q).
- [ ] Termo de consentimento LGPD para dados de frequência cardíaca: sistema pronto (D45); falta a revisão jurídica do texto e publicar.

## Prompt para o Claude Code

Exporte este documento em Markdown, salve como `docs/SPEC.md` na raiz de um repositório vazio e cole o prompt abaixo no Claude Code. Ele cobre a fundação e a TV com simulador; as fases seguintes vêm em sessões próprias.

```text
Você vai iniciar o "SlimFit Pulse", sistema de frequencímetro que substitui o Moovz na academia SlimFit. A especificação completa está em docs/SPEC.md: leia inteira antes de começar e siga-a como fonte da verdade.

Stack:
- Monorepo com pnpm workspaces.
- apps/web: Next.js (App Router) + TypeScript + Tailwind. Gestão (admin/coach) e app da aluna como PWA instalável, com rotas e permissões por perfil.
- supabase/: migrations SQL, RLS por perfil e academia_id em todas as tabelas, seed com dados de exemplo (1 academia, 1 sala, tipos SlimFit e Circuito, 10 pulseiras 40–49, 12 alunas fictícias, grade semanal).
- apps/tv: app Android nativo em Kotlin + Jetpack Compose para TV box (Android TV), distribuído como APK fora da Play Store.
- packages/shared: tipos e regras de negócio compartilhadas (zonas, pontos, calorias Keytel, regra da "aula da vez").

Nesta sessão, entregue:
1. Estrutura do monorepo, README com como rodar tudo localmente e .env.example (sem segredos reais).
2. Schema completo do Supabase conforme a seção "Modelo de dados", com RLS, a restrição de uma pulseira por aula em andamento e o seed.
3. Funções puras em packages/shared, com testes unitários: cálculo de zona pela % da FC máxima, pontos por minuto por tipo de aula, calorias (Keytel), minutos ativos, filtro de picos e preenchimento de quedas de até 10 s, e a regra de vinculação (aula em andamento tem prioridade; a próxima abre 15 min antes; nunca duas ao mesmo tempo).
4. No apps/tv: uma interface HeartRateReceiver com três implementações planejadas (BLE Heart Rate 0x180D, ANT+ via ANT Radio Service, ANT+ direto por USB). Implemente agora só o SimulatedReceiver (9 alunas com batimentos realistas subindo e descendo), deixando as outras como stubs documentados.
5. A tela "Aula ao vivo" da TV em Compose, fiel à seção "Telas" da spec: grade 3x3, card na cor da zona, "ZONA 4 · INTENSA" em destaque, medidor com faixa da zona-alvo, Z5 vermelho pulsando, borda piscando na zona-alvo, legenda das zonas, cronômetro crescente, botões iniciar/finalizar. Use o simulador.

Regras de trabalho:
- Antes de escrever código, me mostre um plano curto (pastas, dependências, ordem) e espere meu ok.
- Se a spec for ambígua, pergunte em vez de inventar; registre decisões em docs/DECISOES.md.
- Commits pequenos e descritivos por etapa.
- Nada de chaves, senhas ou dados reais de alunas no repositório.
```
