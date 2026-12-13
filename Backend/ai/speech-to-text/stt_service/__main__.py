import uvicorn

from stt_service.config import Settings


if __name__ == "__main__":
    settings = Settings.from_environment()
    uvicorn.run(
        "stt_service.main:app",
        host=settings.host,
        port=settings.port,
        workers=1,
        access_log=False,
    )

