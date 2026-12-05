FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY vibeai ./vibeai
ENV OLLAMA_URL=http://host.docker.internal:11434 \
    VIBEAI_MODEL=qwen2.5:3b-instruct
EXPOSE 8000
CMD ["uvicorn", "vibeai.main:app", "--host", "0.0.0.0", "--port", "8000"]
