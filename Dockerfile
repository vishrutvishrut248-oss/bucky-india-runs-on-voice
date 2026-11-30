FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PORT=3000

WORKDIR /app

# Copy the web companion and Bucky's local Hinglish/Hindi/English intent engine
COPY web/ /app/web/
COPY bucky-android/ml-training/ /app/bucky-android/ml-training/
COPY docs/ /app/docs/
COPY README.md /app/README.md

EXPOSE 3000

CMD ["python3", "/app/web/server.py"]
