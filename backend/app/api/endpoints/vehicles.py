from typing import List, Optional
from fastapi import APIRouter, Depends, HTTPException, status, Query
from sqlalchemy.orm import Session
from sqlalchemy import or_

from app.db.database import get_db
from app.models.vehicle import Vehicle
from app.models.user import User
from app.schemas.vehicle import VehicleCreate, VehicleUpdate, VehicleResponse
from app.api.deps import get_current_user, require_admin

router = APIRouter()

@router.post("", response_model=VehicleResponse, status_code=status.HTTP_201_CREATED)
def create_vehicle(
    vehicle_in: VehicleCreate,
    db: Session = Depends(get_db),
    admin_user: User = Depends(require_admin)
):
    """
    Creates and persists a new vehicle record in the inventory database (Admin only).
    Connected to: Frontend Add Vehicle Modal/Form (POST /api/vehicles)
    Requires: Database Session (get_db), require_admin dependency, VehicleCreate schema
    """
    new_vehicle = Vehicle(
        maker=vehicle_in.maker,
        model=vehicle_in.model,
        year=vehicle_in.year,
        category=vehicle_in.category,
        price=vehicle_in.price,
        quantity=vehicle_in.quantity
    )
    db.add(new_vehicle)
    db.commit()
    db.refresh(new_vehicle)
    return new_vehicle

@router.get("", response_model=List[VehicleResponse])
def get_all_vehicles(
    db: Session = Depends(get_db)
):
    """
    Retrieves all vehicle records from the database.
    Connected to: Frontend Vehicle Catalog / Main Dashboard (GET /api/vehicles)
    Requires: Database Session (get_db)
    """
    return db.query(Vehicle).all()

@router.get("/search", response_model=List[VehicleResponse])
def search_vehicles(
    q: Optional[str] = Query(None),
    maker: Optional[str] = Query(None),
    model: Optional[str] = Query(None),
    category: Optional[str] = Query(None),
    min_price: Optional[float] = Query(None),
    max_price: Optional[float] = Query(None),
    db: Session = Depends(get_db)
):
    """
    Filters and searches vehicles based on search text, maker, model, category, and price range filters.
    Connected to: Frontend Search & Filter Bar (GET /api/vehicles/search)
    Requires: Database Session (get_db), Query parameters
    """
    query = db.query(Vehicle)
    if q:
        query = query.filter(
            or_(
                Vehicle.maker.ilike(f"%{q}%"),
                Vehicle.model.ilike(f"%{q}%")
            )
        )
    if maker:
        query = query.filter(Vehicle.maker.ilike(f"%{maker}%"))
    if model:
        query = query.filter(Vehicle.model.ilike(f"%{model}%"))
    if category:
        query = query.filter(Vehicle.category.ilike(f"%{category}%"))
    if min_price is not None:
        query = query.filter(Vehicle.price >= min_price)
    if max_price is not None:
        query = query.filter(Vehicle.price <= max_price)
    
    return query.all()

@router.put("/{vehicle_id}", response_model=VehicleResponse)
def update_vehicle(
    vehicle_id: int,
    vehicle_in: VehicleUpdate,
    db: Session = Depends(get_db),
    admin_user: User = Depends(require_admin)
):
    """
    Updates details of an existing vehicle in the database by ID (Admin only).
    Connected to: Frontend Edit Vehicle Modal/Form (PUT /api/vehicles/{vehicle_id})
    Requires: Database Session (get_db), require_admin dependency, VehicleUpdate schema
    """
    vehicle = db.query(Vehicle).filter(Vehicle.id == vehicle_id).first()
    if not vehicle:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Vehicle not found"
        )
    
    update_data = vehicle_in.model_dump(exclude_unset=True)
    for field, value in update_data.items():
        setattr(vehicle, field, value)
    
    db.commit()
    db.refresh(vehicle)
    return vehicle

@router.delete("/{vehicle_id}", status_code=status.HTTP_200_OK)
def delete_vehicle(
    vehicle_id: int,
    db: Session = Depends(get_db),
    admin_user: User = Depends(require_admin)
):
    """
    Deletes a vehicle record permanently from the database (Admin only).
    Connected to: Frontend Delete Vehicle button (DELETE /api/vehicles/{vehicle_id})
    Requires: Database Session (get_db), require_admin dependency
    """
    vehicle = db.query(Vehicle).filter(Vehicle.id == vehicle_id).first()
    if not vehicle:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Vehicle not found"
        )
    
    db.delete(vehicle)
    db.commit()
    return {"message": "Vehicle deleted successfully"}

from app.schemas.purchase import PurchaseCreate, PurchaseResponse
from app.services.purchase import create_purchase_record

@router.post("/{vehicle_id}/purchase", response_model=PurchaseResponse)
def purchase_vehicle(
    vehicle_id: int,
    purchase_in: Optional[PurchaseCreate] = None,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user)
):
    """
    Processes a vehicle purchase for the authenticated user, updates stock, and records purchase history.
    Connected to: Frontend Purchase Modal / Buy Now button (POST /api/vehicles/{vehicle_id}/purchase)
    Requires: Database Session (get_db), get_current_user dependency, create_purchase_record service
    """
    return create_purchase_record(
        db=db,
        user=current_user,
        vehicle_id=vehicle_id,
        purchase_in=purchase_in
    )


@router.post("/{vehicle_id}/restock", response_model=VehicleResponse)
def restock_vehicle(
    vehicle_id: int,
    amount: int = Query(1, ge=1),
    db: Session = Depends(get_db),
    admin_user: User = Depends(require_admin)
):
    """
    Increases the inventory quantity for a specific vehicle by the given amount (Admin only).
    Connected to: Frontend Restock inventory control (POST /api/vehicles/{vehicle_id}/restock)
    Requires: Database Session (get_db), require_admin dependency, Query parameter 'amount'
    """
    vehicle = db.query(Vehicle).filter(Vehicle.id == vehicle_id).with_for_update().first()
    if not vehicle:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Vehicle not found"
        )
    
    vehicle.quantity += amount
    db.commit()
    db.refresh(vehicle)
    return vehicle
