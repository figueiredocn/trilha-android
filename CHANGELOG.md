# Novidades do Trilha para Android

## 0.1.2

- Tratamento automático de erros. O app decide sozinho o que fazer em cada caso:
  - **Verificação de robô do YouTube:** espera alguns segundos e tenta de novo; se continuar, pula a música.
  - **Vídeo com restrição** (idade, país, privado, pago): pula na hora e avisa o motivo.
  - **Sem internet:** pausa sem pular nada e continua sozinho quando a conexão voltar.
  - **Endereço do áudio expirado:** pega um novo e continua do mesmo ponto, sem você perceber.
  - **Várias falhas seguidas:** para de tocar em vez de pular a fila inteira e explica o que houve.
- Avisos curtos na tela dizendo o que aconteceu ("Pulando “…”: …", "Internet de volta. Continuando…").

## 0.1.1

- Correção: algumas músicas não tocavam e mostravam "ERROR_CODE_IO_UNSPECIFIED". O YouTube estava pedindo "confirme que você não é um robô". Agora o Trilha gera o comprovante de navegador (poToken) dentro do próprio app, como o NewPipe faz.
- Os pedidos de áudio ao YouTube seguem o mesmo formato do NewPipe, o que reduz recusas e cortes.
- Mensagens de erro claras (restrição de idade, vídeo indisponível no Brasil, sem internet etc.) no lugar de códigos técnicos.
- Novo em Ajustes: "Enviar relatório de erros", para mandar os detalhes de uma falha.

## 0.1.0

- Primeira versão do Trilha para Android.
- Toca em segundo plano e com a tela bloqueada, com controles na notificação, na tela de bloqueio e nos botões do fone Bluetooth.
- Busca no YouTube, links de vídeo ou playlist e "Compartilhar › Trilha" direto do app do YouTube.
- Fila (deslize para remover), histórico, playlists salvas no aparelho e Curtidas.
- Modo rádio com músicas parecidas e "rádio sem pausa".
- Troca rápida: a próxima música já fica preparada. Baixar antes só no Wi-Fi, para músicas de até 15 minutos.
- Economia de dados no 4G/5G e cache de até 400 MB.
- Importa as playlists do Trilha para PC (arquivo dados.json).
- Termo de uso e licença com aceite obrigatório, registrado no aparelho e exportável em Ajustes.
- Avisa quando sai versão nova no GitHub.
