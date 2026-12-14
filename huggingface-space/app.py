import spaces  # Must be imported before torch for ZeroGPU initialization.
import torch
import gradio as gr
from transformers import AutoModelForCausalLM, AutoTokenizer

MODEL_ID = "Qwen/Qwen2.5-1.5B-Instruct"

tokenizer = AutoTokenizer.from_pretrained(MODEL_ID)
model = AutoModelForCausalLM.from_pretrained(
    MODEL_ID,
    torch_dtype=torch.bfloat16,
    low_cpu_mem_usage=True,
)
model.to("cuda")
model.eval()


@spaces.GPU(duration=60)
def chat(prompt: str) -> str:
    """Answer a user message with the Veloce AI language model."""
    prompt = (prompt or "").strip()[:12000]
    if not prompt:
        return "Digite uma mensagem para começar."

    messages = [
        {"role": "system", "content": "Você é o Veloce AI. Responda em português brasileiro, com clareza e objetividade."},
        {"role": "user", "content": prompt},
    ]
    input_ids = tokenizer.apply_chat_template(
        messages,
        add_generation_prompt=True,
        return_tensors="pt",
    ).to("cuda")

    with torch.inference_mode():
        output = model.generate(
            input_ids,
            max_new_tokens=384,
            do_sample=True,
            temperature=0.7,
            top_p=0.9,
            repetition_penalty=1.08,
            pad_token_id=tokenizer.eos_token_id,
        )

    generated = output[0][input_ids.shape[-1]:]
    return tokenizer.decode(generated, skip_special_tokens=True).strip()


demo = gr.Interface(
    fn=chat,
    inputs=gr.Textbox(label="Mensagem", lines=5, max_lines=12),
    outputs=gr.Textbox(label="Resposta do Veloce AI", lines=8),
    title="Veloce AI — Qwen ZeroGPU",
    description="Protótipo gratuito com modelo aberto. O uso depende da cota e da fila do Hugging Face ZeroGPU.",
    api_name="chat",
)

if __name__ == "__main__":
    demo.queue(default_concurrency_limit=1).launch()
