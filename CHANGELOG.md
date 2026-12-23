# Novidades do Trilha para Android

## 0.2.1

- **Remover uma música do download:** no menu ⋮ da música, dentro de uma playlist offline. Dá para baixá-la de novo pelo mesmo menu.
- **Tocar com menos interrupções:** quando o YouTube limita a conexão, o Trilha espera em silêncio e segue pelas músicas baixadas ou já guardadas. Só avisa quando não tem outro jeito.
- **Downloads mais estáveis:** uma música por vez, com nova tentativa automática quando alguma falha.
- **Sem internet:** o player segue pelas músicas baixadas em vez de parar.
- **Registro de erros mais completo:** inclui as falhas de download e os casos em que o app fecha sozinho.

## 0.2.0

**Termos de uso atualizados (versão 1.1).** Ao abrir, o app pede um novo aceite: os termos agora incluem as playlists offline, o pular partes sem música e o widget.

- **Player novo:** o fundo ganha as cores da capa, a capa aparece em alta qualidade e sem faixas pretas, e a barra de progresso ficou fina. No topo aparece de onde vem a música ("Tocando da playlist…", "Modo rádio"). Os botões Rádio, Timer e Fila ganharam nome, e "A seguir" mostra as próximas músicas com o selo PRONTA.
- **Tela deitada e tablet:** o player se adapta e mostra a capa ao lado dos controles.
- **Widget da tela inicial** em três tamanhos (pequeno, médio e grande): play, pausa e próxima sem abrir o app. O grande também tem Rádio, Fila e "A seguir".
- **Playlists offline:** baixe uma playlist para ouvir sem internet, só no Wi-Fi por padrão, com opção de qualidade econômica. Os arquivos ficam protegidos dentro do app.
- **Reordenar playlists:** segure a alça ao lado da música e arraste.
- **Timer de sono:** 15 a 90 minutos ou "no fim desta música".
- **Pular partes sem música:** introduções e falas dos clipes são puladas sozinhas (SponsorBlock). Dá para desligar em Ajustes.
- **Ícone do Trilha animado** no Início enquanto uma música toca.
- **Correções:** títulos que ficavam quase invisíveis e ícones deformados (rádio, coração, busca e menu).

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
