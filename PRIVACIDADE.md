# Política de Privacidade — Trilha para Android

**Vigência:** 23 de dezembro de 2026

## Resumo

O Trilha **não coleta, não armazena em servidores, não compartilha e não vende** dados pessoais. Ele não tem conta, login, anúncios, análise de uso nem rastreamento.

## O que fica no seu aparelho

Todos os dados abaixo ficam **somente** no armazenamento interno do app e são apagados se você desinstalá-lo:

| Dado | Arquivo |
|---|---|
| Fila, playlists, Curtidas, histórico e ajustes | `files/dados.json` |
| Registro do aceite dos termos | `files/termos/` (`aceite.json`, cópia dos termos, `aceites.log`) |
| Áudios em cache (até 400 MB) | `cache/audio/` |
| Músicas baixadas das playlists offline | `files/offline/` (protegidas, só o app lê) |
| Estado e capa mostrados no widget | `files/widget.json`, `files/widget_cover.png` |
| Registro de erros, se houver | `files/erros.log` (só sai do aparelho se você enviar) |
| Atualizações baixadas | `cache/updates/` |

O registro do aceite inclui o modelo do aparelho e a versão do Android. Ele serve apenas como comprovante para você e **não é enviado a ninguém**, a menos que você mesmo o exporte.

## Conexões feitas pelo app

- **YouTube (Google):** para buscar, ler playlists e tocar o áudio. O YouTube recebe dados técnicos normais de qualquer conexão, como o endereço IP, conforme a [Política de Privacidade do Google](https://policies.google.com/privacy).
- **GitHub:** para verificar e baixar atualizações, conforme a [Política de Privacidade do GitHub](https://docs.github.com/pt/site-policy/privacy-policies/github-general-privacy-statement).
- **i.ytimg.com:** para mostrar as capas das músicas.
- **SponsorBlock (sponsor.ajay.app):** se "Pular partes sem música" estiver ligado, o app envia só o código do vídeo para saber onde ficam as introduções e falas. Veja a [política do SponsorBlock](https://wiki.sponsor.ajay.app/w/Privacy_Policy).

Nenhuma dessas conexões leva dados seus ao desenvolvedor.

## Seus direitos (LGPD)

Como o desenvolvedor não trata dados pessoais seus, não há dados para consultar, corrigir ou excluir junto a ele. Para apagar tudo, desinstale o app ou use **Configurações do Android › Apps › Trilha › Armazenamento › Limpar dados**.

## Contato

https://github.com/figueiredocn/trilha-android/issues
