"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import {
  CalendarDays,
  Clock3,
  LocateFixed,
  MapPin,
  Navigation,
  Sparkles,
} from "lucide-react";
import {
  getHealingCampSettings,
  type HealingCampSettings,
} from "../lib/api";

type LocationStatus = "idle" | "loading" | "ready" | "denied" | "unsupported";

function distanceInKm(
  customerLatitude: number,
  customerLongitude: number,
  centerLatitude: number,
  centerLongitude: number,
) {
  const earthRadiusKm = 6371;
  const latitudeDelta = (centerLatitude - customerLatitude) * Math.PI / 180;
  const longitudeDelta = (centerLongitude - customerLongitude) * Math.PI / 180;
  const customerLat = customerLatitude * Math.PI / 180;
  const centerLat = centerLatitude * Math.PI / 180;
  const haversine = Math.sin(latitudeDelta / 2) ** 2
    + Math.cos(customerLat) * Math.cos(centerLat) * Math.sin(longitudeDelta / 2) ** 2;
  return earthRadiusKm * 2 * Math.atan2(Math.sqrt(haversine), Math.sqrt(1 - haversine));
}

export default function ThursdayHealingCamp() {
  const [settings, setSettings] = useState<HealingCampSettings | null>(null);
  const [loadError, setLoadError] = useState(false);
  const [locationStatus, setLocationStatus] = useState<LocationStatus>("idle");
  const [distance, setDistance] = useState<number | null>(null);

  useEffect(() => {
    let active = true;
    getHealingCampSettings()
      .then((result) => {
        if (active) setSettings(result);
      })
      .catch(() => {
        if (active) setLoadError(true);
      });
    return () => { active = false; };
  }, []);

  function requestLocation() {
    if (!navigator.geolocation) {
      setLocationStatus("unsupported");
      return;
    }
    setLocationStatus("loading");
    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (!settings) return;
        setDistance(distanceInKm(
          position.coords.latitude,
          position.coords.longitude,
          settings.latitude,
          settings.longitude,
        ));
        setLocationStatus("ready");
      },
      () => setLocationStatus("denied"),
      { enableHighAccuracy: false, timeout: 10_000, maximumAge: 300_000 },
    );
  }

  if (loadError) {
    return (
      <section className="section healing-camp-section" id="thursday-healing-camp">
        <div className="container healing-camp-card">
          <div className="healing-camp-copy">
            <div className="healing-camp-eyebrow"><Sparkles size={15} aria-hidden="true" /> Thursday Free Healing Camp</div>
            <h2 className="serif">Thursday Free Healing Camp</h2>
            <p role="alert">Camp details are temporarily unavailable. Please try again later.</p>
          </div>
        </div>
      </section>
    );
  }
  if (!settings || !settings.enabled) return null;

  const availableDate = settings.upcomingDates.find((item) => item.remainingCapacity > 0)?.date;
  const bookingEnabled = settings.bookingAvailable && Boolean(availableDate);

  return (
    <section className="section healing-camp-section" id="thursday-healing-camp">
      <div className="container healing-camp-card">
        <div className="healing-camp-copy">
          <div className="healing-camp-eyebrow"><Sparkles size={15} aria-hidden="true" /> Thursday Free Healing Camp</div>
          <h2 className="serif">Thursday Free Healing Camp</h2>
          <p>
            Experience the benefits of energy healing in a peaceful and supportive environment.
            Join our free healing camp every Thursday.
          </p>
          <div className="healing-camp-facts">
            <span><CalendarDays size={18} aria-hidden="true" /><strong>Every Thursday</strong></span>
            <span><Clock3 size={18} aria-hidden="true" /><strong>{settings.timings}</strong></span>
            <span className="healing-camp-free"><Sparkles size={18} aria-hidden="true" /><strong>FREE Healing Camp</strong></span>
          </div>
          <div className="healing-camp-address">
            <MapPin size={19} aria-hidden="true" />
            <div>
              <small>Healing Center address</small>
              <a href={settings.mapsDestinationUrl} target="_blank" rel="noreferrer">
                {settings.address}
              </a>
            </div>
          </div>
          <div className="healing-camp-location">
            <div>
              <small>Distance from your current location</small>
              <strong>
                {locationStatus === "ready" && distance !== null
                  ? `${distance.toFixed(1)} km`
                  : "Location not shared"}
              </strong>
            </div>
            <button className="healing-camp-location-button" type="button" onClick={requestLocation} disabled={locationStatus === "loading"}>
              <LocateFixed size={16} aria-hidden="true" />
              {locationStatus === "loading" ? "Getting location…" : "Use my location"}
            </button>
          </div>
          {(locationStatus === "denied" || locationStatus === "unsupported") && (
            <p className="healing-camp-location-note" role="status">
              Location permission is unavailable. You can still open Google Maps for manual directions.
            </p>
          )}
        </div>
        <div className="healing-camp-actions">
          <span className="healing-camp-free-badge">FREE</span>
          <p>Peaceful support. No fee. A warm welcome for every visitor.</p>
          <a className="btn btn-outline" href={settings.mapsDestinationUrl} target="_blank" rel="noreferrer">
            <Navigation size={16} aria-hidden="true" /> Get Directions
          </a>
          {bookingEnabled
            ? <Link className="btn btn-primary" href={`/book?camp=thursday&date=${availableDate}`}>
                Book Free Healing Session
              </Link>
            : <button className="btn btn-primary" type="button" disabled>Booking currently unavailable</button>}
        </div>
      </div>
    </section>
  );
}
