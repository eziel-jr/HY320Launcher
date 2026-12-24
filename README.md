# HY320 Launcher

Launcher Android leve para o projetor HY320 Mini.

## Recursos
- Interface escura inspirada em centrais de TV.
- Detecta automaticamente aplicativos com ícone de launcher.
- Navegação por setas e botão OK do controle remoto.
- Atalhos para Configurações e atualização da lista.
- Pode ser escolhido como tela inicial se o firmware oferecer essa opção.

## Gerar o APK
Cada push na branch `main` inicia a compilação pelo GitHub Actions. Também é possível iniciar manualmente em **Actions → Build HY320 Launcher APK → Run workflow**.

Ao concluir, abra a execução e baixe o artefato **HY320Launcher-debug**. Dentro do ZIP estará o arquivo `app-debug.apk`.

## Instalação
Copie o APK para um pendrive, conecte ao projetor e abra pelo gerenciador de arquivos. Caso necessário, autorize a instalação de fontes desconhecidas para esse gerenciador.
