# Integração Hugging Face ZeroGPU — Veloce AI

## O que foi preparado

- `huggingface-space/app.py`: Space Gradio com Qwen2.5-1.5B-Instruct, usando `@spaces.GPU`.
- `huggingface-space/requirements.txt` e `README.md`: dependências e configuração do Space.
- Backend FastAPI: encaminha `POST /api/chat` para o Space usando `gradio_client`, quando `HF_SPACE_ID` estiver definido.
- O caminho antigo OpenAI-compatible continua disponível como fallback.

## Criar o Space (ação manual necessária)

Não foi criado automaticamente porque este repositório não tem uma conexão/autorização de escrita na conta Hugging Face do usuário.

1. Entre em https://huggingface.co/new-space.
2. Dê o nome `veloce-ai-zerogpu`.
3. Selecione SDK **Gradio** e visibilidade **Public**.
4. Selecione hardware **ZeroGPU** em Settings → Hardware. Não escolha GPU dedicada ou plano pago.
5. Envie os três arquivos desta pasta (`app.py`, `requirements.txt`, `README.md`) para a raiz do Space.
6. Aguarde o build e copie o identificador `SEU_USUARIO/veloce-ai-zerogpu`.

## Conectar o backend

No Render, adicione somente a variável:

- `HF_SPACE_ID` = `SEU_USUARIO/veloce-ai-zerogpu`

Não é necessário configurar `AI_BASE_URL` ou `AI_API_KEY` para esta integração. `HF_TOKEN` é opcional; sem ele, o Space público é chamado sem autenticação. Não coloque token no APK ou no GitHub.

Depois de salvar a variável, faça deploy manual do serviço e teste:

- `GET /health` deve informar `provider: huggingface-zerogpu`.
- `POST /api/chat` com JSON `{"message":"Olá, Veloce!"}`.

## Custo e limites

Mantenha hardware ZeroGPU. Não selecione GPU dedicada, não assine PRO e não adicione créditos. A documentação do Hugging Face informa cota gratuita de GPU de 5 minutos por dia para contas gratuitas e fila compartilhada. Isso não é uso ilimitado e pode não atender a vários usuários simultâneos.

## Limitações

Esta integração cobre chat de texto. Não implementa geração de imagem, vídeo, voz ou leitura multimodal de arquivos. O modelo pode demorar para iniciar, ficar na fila ou atingir a cota diária.
