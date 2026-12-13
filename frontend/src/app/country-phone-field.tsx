"use client";

import { useEffect, useMemo, useRef, useState, type KeyboardEvent } from "react";
import { Check, ChevronDown, Search } from "lucide-react";
import {
  getCountries,
  getCountryCallingCode,
  parsePhoneNumberFromString,
  type CountryCode,
} from "libphonenumber-js/max";

const suggestedRegions: CountryCode[] = [
  "IN", "US", "GB", "CA", "AU", "AE", "SG", "MY", "LK", "NZ", "DE", "FR",
];

const regionDisplayNames = typeof Intl !== "undefined"
  ? new Intl.DisplayNames(["en"], { type: "region" })
  : null;

export function countryName(region: CountryCode): string {
  return regionDisplayNames?.of(region) ?? region;
}

export function countryFlag(region: CountryCode): string {
  return Array.from(region)
    .map((character) => String.fromCodePoint(127397 + character.charCodeAt(0)))
    .join("");
}

export function normalizeInternationalPhone(nationalNumber: string, region: CountryCode): string {
  const input = nationalNumber.trim();
  if (!input) return "";
  const parsed = parsePhoneNumberFromString(input, region)
    ?? parsePhoneNumberFromString(input.startsWith("+") ? input : `+${getCountryCallingCode(region)}${input}`);
  return parsed?.isValid() ? parsed.format("E.164") : "";
}

export function isValidInternationalPhone(nationalNumber: string, region: CountryCode): boolean {
  return Boolean(normalizeInternationalPhone(nationalNumber, region));
}

type CountryPhoneFieldProps = {
  region: CountryCode;
  nationalNumber: string;
  phoneLabel: string;
  countryLabel: string;
  optionalPhoneFormat: string;
  required?: boolean;
  namePrefix: string;
  onChange: (region: CountryCode, nationalNumber: string, e164: string) => void;
  onValidityChange?: (valid: boolean) => void;
};

export default function CountryPhoneField({
  region,
  nationalNumber,
  phoneLabel,
  countryLabel,
  optionalPhoneFormat,
  required = true,
  namePrefix,
  onChange,
  onValidityChange,
}: CountryPhoneFieldProps) {
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState("");
  const [activeIndex, setActiveIndex] = useState(0);
  const [touched, setTouched] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const searchRef = useRef<HTMLInputElement>(null);

  const allCountries = useMemo(() => getCountries(), []);
  const suggestedSet = useMemo(() => new Set(suggestedRegions), []);
  const remainingCountries = useMemo(
    () => allCountries
      .filter((country) => !suggestedSet.has(country))
      .sort((a, b) => countryName(a).localeCompare(countryName(b), "en")),
    [allCountries, suggestedSet],
  );

  const filteredCountries = useMemo(() => {
    const query = search.trim().toLowerCase().replace("+", "");
    const ordered = [...suggestedRegions.filter((country) => allCountries.includes(country)), ...remainingCountries];
    if (!query) return ordered;
    return ordered.filter((country) => {
      const callingCode = getCountryCallingCode(country);
      return countryName(country).toLowerCase().includes(query)
        || country.toLowerCase().includes(query)
        || callingCode.includes(query);
    });
  }, [allCountries, remainingCountries, search]);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", handleOutside);
    window.requestAnimationFrame(() => searchRef.current?.focus());
    return () => document.removeEventListener("mousedown", handleOutside);
  }, [open]);

  const e164 = normalizeInternationalPhone(nationalNumber, region);
  const valid = !required || (Boolean(nationalNumber.trim()) && Boolean(e164));
  useEffect(() => {
    onValidityChange?.(valid);
  }, [e164, nationalNumber, onValidityChange, valid]);

  function selectCountry(country: CountryCode) {
    onChange(country, nationalNumber, normalizeInternationalPhone(nationalNumber, country));
    setOpen(false);
    setSearch("");
  }

  function handleNationalNumber(value: string) {
    const phoneText = value.trim().replace(/[^\d+]/g, "");
    onChange(region, phoneText, normalizeInternationalPhone(phoneText, region));
    setTouched(true);
  }

  function handleSearchKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      event.preventDefault();
      setOpen(false);
    } else if (event.key === "ArrowDown") {
      event.preventDefault();
      setActiveIndex((current) => Math.min(current + 1, filteredCountries.length - 1));
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setActiveIndex((current) => Math.max(current - 1, 0));
    } else if (event.key === "Enter" && filteredCountries[activeIndex]) {
      event.preventDefault();
      selectCountry(filteredCountries[activeIndex]);
    }
  }

  const showInvalid = touched && required && nationalNumber.trim() && !valid;

  return (
    <div className="country-phone-grid">
      <label className="country-phone-country">
        <span className="booking-field-label">{countryLabel}{required && <span className="booking-required-mark" aria-hidden="true">*</span>}</span>
        <div className="country-selector" ref={rootRef}>
          <button
            className="country-selector-trigger"
            type="button"
            aria-haspopup="listbox"
            aria-expanded={open}
            onClick={() => setOpen((current) => !current)}
          >
            <span aria-hidden="true">{countryFlag(region)}</span>
            <span className="country-selector-name">{countryName(region)}</span>
            <strong>+{getCountryCallingCode(region)}</strong>
            <ChevronDown size={15} aria-hidden="true" />
          </button>
          {open && (
            <div className="country-selector-popup">
              <div className="country-selector-search">
                <Search size={15} aria-hidden="true" />
                <input
                  ref={searchRef}
                  value={search}
                  onChange={(event) => {
                    setSearch(event.target.value);
                    setActiveIndex(0);
                  }}
                  onKeyDown={handleSearchKeyDown}
                  placeholder="Search country or code"
                  aria-label="Search countries"
                />
              </div>
              <div className="country-selector-list" role="listbox" aria-label="Countries">
                {!search && <div className="country-selector-heading">Suggested</div>}
                {filteredCountries.map((country, index) => {
                  const previous = index > 0 ? filteredCountries[index - 1] : null;
                  const showRemainingHeading = !search && previous && suggestedRegions.includes(previous) && !suggestedRegions.includes(country);
                  return (
                    <div key={country}>
                      {showRemainingHeading && <div className="country-selector-heading">All countries</div>}
                      <button
                        type="button"
                        role="option"
                        aria-selected={region === country}
                        className={`country-selector-option ${activeIndex === index ? "active" : ""}`}
                        onMouseEnter={() => setActiveIndex(index)}
                        onClick={() => selectCountry(country)}
                      >
                        <span className="country-selector-flag" aria-hidden="true">{countryFlag(country)}</span>
                        <span className="country-selector-option-name">{countryName(country)}</span>
                        <strong>+{getCountryCallingCode(country)}</strong>
                        {region === country && <Check size={14} aria-hidden="true" />}
                      </button>
                    </div>
                  );
                })}
                {filteredCountries.length === 0 && (
                  <p className="country-selector-empty">No matching countries</p>
                )}
              </div>
            </div>
          )}
        </div>
      </label>
      <label className="country-phone-number">
        <span className="booking-field-label">{phoneLabel}{required && <span className="booking-required-mark" aria-hidden="true">*</span>}</span>
        <input
          name={`${namePrefix}-phone`}
          type="tel"
          inputMode="tel"
          autoComplete="tel-national"
          required={required}
          maxLength={20}
          placeholder="9876543210"
          value={nationalNumber}
          aria-invalid={showInvalid ? "true" : "false"}
          aria-describedby={showInvalid ? `${namePrefix}-phone-error` : `${namePrefix}-phone-format`}
          onBlur={() => setTouched(true)}
          onChange={(event) => handleNationalNumber(event.target.value)}
        />
        {showInvalid ? (
          <small className="booking-field-error" id={`${namePrefix}-phone-error`}>
            Enter a valid phone number for {countryName(region)}.
          </small>
        ) : (
          <small id={`${namePrefix}-phone-format`}>{optionalPhoneFormat}</small>
        )}
      </label>
    </div>
  );
}
