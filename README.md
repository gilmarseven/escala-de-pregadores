# Escala de Pregadores

Aplicativo Android (Kotlin + Jetpack Compose) para organizar a escala de pregadores de uma igreja.
Funciona totalmente offline: os dados ficam guardados no próprio celular.

## O que o app faz

- **Primeira abertura:** nome da igreja, logotipo opcional e horários habituais dos cultos (editáveis depois em ⚙️).
- **Agenda do mês:** quartas, sábados de manhã e domingos são criados automaticamente. Voltar a um mês já
  organizado mantém tudo, sem duplicar.
- **Sábado à tarde:** botão "Adicionar programação à tarde" dentro de cada sábado (título, horário e responsável).
- **Conferências:** "Adicionar conferência" acrescenta a sexta-feira e vincula os cultos de sábado e domingo.
- **Cultos:** escolher/trocar pregador, tema opcional, situação (A definir, Aguardando confirmação, Confirmado)
  e horário diferente só para aquele culto.
- **Pregadores:** nome e telefone opcional. Com telefone, aparece "Convidar pelo WhatsApp" (mensagem pronta
  para revisar e enviar). O telefone nunca aparece na foto nem no PDF.
- **Compartilhar como foto:** semana ou mês, com prévia; PNG pelo menu do Android (WhatsApp etc.) ou salvo em
  *Imagens/Escala de Pregadores*. Meses longos viram várias imagens, sem separar os cultos do mesmo dia.
- **Imprimir agenda:** PDF A4 em preto e branco, com logotipo e data da última atualização; "Imprimir",
  "Salvar PDF" e "Enviar PDF".

A foto e o PDF saem sempre da mesma agenda salva.

## Como baixar o APK

1. No GitHub, abra o repositório e clique em **Releases** (coluna da direita).
2. Na versão mais recente, em **Assets**, toque em **EscalaDePregadores.apk**.
3. No celular, abra o arquivo baixado. Se o Android pedir, permita instalar apps desta fonte.

Cada envio para o branch `main` gera uma nova versão automaticamente (aba **Actions** → "Gerar APK").
O APK também fica disponível na própria execução, em **Artifacts**.

### Atualizações sem perder dados

Para instalar versões novas por cima da antiga, todas precisam da mesma assinatura. Cadastre em
*Settings → Secrets and variables → Actions*: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Sem esses segredos o APK é assinado com uma chave de depuração temporária.

## Verificação automática

O fluxo roda testes do cenário completo (abrir mês, pregador no sábado de manhã, programação à tarde,
conferência sexta–domingo, troca de pregador, foto e PDF, reabertura) e repete o cenário num emulador
Android, anexando à Release o arquivo `verificacao.zip` com as imagens, o PDF e capturas de tela.

## Compilar no computador

Android Studio (Ladybug ou mais novo) → abrir a pasta → *Build → Build APK(s)*. Ou no terminal: `./gradlew assembleRelease`.
