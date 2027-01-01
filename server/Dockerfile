FROM python:3.13-slim
WORKDIR /app
COPY server.py /app/server.py
ENV PORT=8080 PYTHONUNBUFFERED=1
EXPOSE 8080
CMD ["python3", "/app/server.py"]
