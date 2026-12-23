# Veloce IA

Aplicativo Android com interface WebView local e experiência multimodal em português.

## Identidade visual
- Nome do aplicativo: **Veloce IA**
- Ícone: robô futurista em roxo e violeta.
- Interface: tema escuro com detalhes neon violeta.
- Tela inicial com chat, ferramentas, arquivos e criação multimídia.

## Projeto
O aplicativo Android carrega a interface em `app/src/main/assets/index.html`. O código de apoio fica em `app/src/main/assets/` e a atividade Android em `app/src/main/java/com/diogo/ai/MainActivity.kt`.

## Observação sobre a base Open WebUI
Este projeto pode aproveitar conceitos e padrões de interface do Open WebUI, mas não contém uma cópia integral do repositório upstream nem substitui a necessidade de configurar um backend/modelo de IA. A licença do Open WebUI deve ser respeitada caso componentes do projeto original sejam incorporados.

## APK
O GitHub Actions compila a versão debug do Android. Na branch `veloce-ia-robot-branding`, a compilação também publica o arquivo APK na seção **Releases** do GitHub.
