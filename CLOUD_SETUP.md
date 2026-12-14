# Veloce AI — núcleo na nuvem

O aplicativo Android existente foi preservado. Este commit adiciona um backend FastAPI em `backend/` e uma configuração de deploy Docker/Render.

## Importante

O backend não executa modelos no celular nem no computador do usuário. Ele encaminha as conversas para um servidor de inferência compatível com a API OpenAI. Não é necessário colocar uma chave dentro do APK: credenciais opcionais ficam como variáveis privadas no servidor. Porém, algum provedor/servidor de inferência é indispensável para gerar respostas. Hospedagem web estática, sozinha, não fornece IA.

## Variáveis do servidor

- `AI_BASE_URL`: URL base do servidor compatível, sem `/chat/completions` no final.
- `AI_MODEL`: nome do modelo disponível nesse servidor.
- `AI_API_KEY`: opcional; deixe vazio quando o servidor não exigir autenticação.

## Executar/implantar

Use Docker com `backend/Dockerfile` ou conecte o repositório ao Render usando `render.yaml`. Depois de publicar, teste `https://SEU-SERVICO/health` e `POST /api/chat`.

## Limitações atuais

Este primeiro núcleo oferece chat de texto. Geração de imagens, vídeo, voz e análise multimodal precisam de modelos/serviços próprios e serão ativados quando houver endpoints correspondentes. Não são simulados como se estivessem funcionando.


## Cliente Android
A interface usa `cloud.js` para chamar `/api/chat`. Configure a URL HTTPS do servidor pelo botão **Conectar** no app. A chave do provedor deve ficar somente nas variáveis de ambiente do servidor.
