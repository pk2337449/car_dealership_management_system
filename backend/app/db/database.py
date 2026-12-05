from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker, declarative_base
from app.core.config import settings

engine = create_engine(settings.DATABASE_URL, pool_pre_ping=True)
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

Base = declarative_base()

def get_db():
    """
    Creates and yields a database session instance for API request handling and closes it when done.
    Connected to: FastAPI Route Dependencies (app.api.deps)
    Requires: Database Connection (PostgreSQL/SQLite via SessionLocal)
    """
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
