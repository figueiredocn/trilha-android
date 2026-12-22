<p align="center"><b>Trilha para Android</b> — música do YouTube em segundo plano, com a tela bloqueada.</p>

<p align="center"><a href="https://github.com/figueiredocn/trilha-android/releases/latest"><b>⬇ Baixar o APK mais novo</b></a></p>

Versão para celular do [Trilha para PC](https://github.com/figueiredocn/trilha).

## Instalar

1. Baixe **`Trilha-X.Y.Z.apk`** em [Releases](https://github.com/figueiredocn/trilha-android/releases/latest), direto no celular.
2. Toque no arquivo. Na primeira vez, o Android pede para **permitir instalar apps desta fonte**: permita.
3. Abra o Trilha, leia e **aceite os termos de uso**. O app só funciona depois do aceite.
4. Em **Ajustes › Bateria**, toque em **Liberar** para o Android não pausar a música com a tela bloqueada. Celulares Xiaomi, Samsung e Motorola costumam precisar disso.

Requer Android 8.0 ou mais novo.

## O que ele faz

- Toca **em segundo plano e com a tela bloqueada**, com controles na notificação, na tela de bloqueio e no fone Bluetooth.
- Busca, links de vídeo ou playlist, e **Compartilhar › Trilha** pelo app do YouTube.
- Fila, histórico, playlists e Curtidas salvos no aparelho. Também importa as playlists do Trilha para PC.
- Modo rádio, troca rápida de música, economia de dados e cache.
- Avisa quando sai versão nova aqui no GitHub.

## Termos e licença

- **Termos de uso:** [`TERMOS.md`](TERMOS.md). O aceite é obrigatório e fica registrado no aparelho em `files/termos/` (`aceite.json`, cópia dos termos e `aceites.log`). Ele pode ser exportado em **Ajustes › Exportar comprovante do aceite**.
- **Licença do software:** [GNU GPL v3](LICENSE). O app usa o [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), que também é GPL-3.0.

O Trilha não tem vínculo com o YouTube ou o Google. O uso é de responsabilidade do usuário (veja os termos).

## Para desenvolvedores

- Kotlin + Jetpack Compose, Media3 (ExoPlayer + MediaSessionService) e NewPipeExtractor.
- **Lançar versão nova:** mude `trilhaVersionName` e `trilhaVersionCode` em `gradle.properties`, escreva as novidades no `CHANGELOG.md` e dê push no `main`. O GitHub Actions compila, assina e publica.
- **Mudou o texto dos termos?** Atualize `TERMOS.md`, copie para `app/src/main/assets/termos.md` e aumente `Terms.VERSION`. Todos os usuários terão que aceitar de novo.
- **Assinatura:** os secrets `TRILHA_KEYSTORE_BASE64` e `TRILHA_KEYSTORE_PASSWORD` em Settings › Secrets and variables › Actions. Sem eles o build sai com chave de teste e não é publicado.
