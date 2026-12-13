import uvicorn

from tts_service.config import Settings


settings = Settings.from_environment()
uvicorn.run("tts_service.main:app", host=settings.host, port=settings.port, workers=1)

