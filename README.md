# JA Agenda

App Android para agendar mensagens no WhatsApp e no WhatsApp Business. Sem anúncio, grátis e sem internet: tudo fica no celular.

## [Baixar o APK](https://github.com/jadilson25a-dotcom/ja-agenda/raw/main/JA-Agenda.apk)

Versão 0.9, para Android 7 ou mais novo. Depois de baixar, abra o arquivo no celular. Se o Android pedir, autorize instalar apps desta fonte.

O arquivo de backup do app leva os telefones dos seus clientes e a sua chave Pix. Não publique nem mande para outras pessoas.

## O que faz

- Escolhe o contato, escreve a mensagem, marca dia e hora.
- Repete toda semana, todo mês ou todo ano (aniversário).
- Envia sozinho (com o serviço de Acessibilidade ligado) ou só lembra e abre a conversa com o texto pronto.
- Um contato por mensagem. Sem disparo em massa.
- Agenda por dia e semana, sem dois clientes no mesmo horário, com lembrete automático opcional.
- Clientes com aniversário (parabéns automático opcional, no horário escolhido) e lista de quem não aparece há 30 dias.
- Importa uma lista CSV (nome, telefone, vencimento) e agenda um aviso 2 dias antes de cada vencimento, repetido todo mês, às 9h.
- Botão "Renovou" no cliente: próximo vencimento em 1, 3 ou 6 meses, ou outra data.
- Muda o texto e o horário de todos os avisos de vencimento de uma vez.
- Backup num arquivo (sem senha; leva telefones e a chave Pix) e restauração, sem reenviar o que já passou.
- O Resumo do mês soma cada "Renovou" (desde a 0.9).
- Resumo do mês: soma os horários marcados como "Atendido".

## Montar o APK

`./build.sh` gera o APK e o AAB (usa aapt2, javac, dx, zipalign e apksigner; veja as variáveis no começo do script).
A pasta da chave de assinatura não pode ir para repositório público. Sem a mesma chave, a versão nova não instala por cima.

## Testes

`test/RegrasTest.java` (telefone, repetição e conferência do texto) e `test/SmokeTest.java` (telas e alarmes no Robolectric).

Criado por Jadilson Alves.
