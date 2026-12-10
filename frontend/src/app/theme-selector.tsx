"use client";

import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { Check, Palette, X } from "lucide-react";
import { useTheme } from "./theme-provider";
import { getThemeDefinition, type Theme } from "./themes";

export interface ThemeSelectorProps {
  label?: string;
}

export default function ThemeSelector({ label = "Select theme" }: ThemeSelectorProps = {}) {
  const { theme, setTheme, availableThemes } = useTheme();
  const [open, setOpen] = useState(false);
  const [error, setError] = useState("");
  const triggerRef = useRef<HTMLButtonElement>(null);
  const panelRef = useRef<HTMLDivElement>(null);

  const currentDefinition = getThemeDefinition(theme);

  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (
        triggerRef.current &&
        !triggerRef.current.contains(event.target as Node) &&
        panelRef.current &&
        !panelRef.current.contains(event.target as Node)
      ) {
        setOpen(false);
      }
    }
    function handleKeydown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        setOpen(false);
        triggerRef.current?.focus();
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    document.addEventListener("keydown", handleKeydown);
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
      document.removeEventListener("keydown", handleKeydown);
    };
  }, []);

  const positionPanel = useCallback(() => {
    if (!open || !triggerRef.current || !panelRef.current) return;
    const rect = triggerRef.current.getBoundingClientRect();
    const panelRect = panelRef.current.getBoundingClientRect();
    let top = rect.bottom + 8;
    let left = rect.left;
    if (left + panelRect.width > window.innerWidth - 12) {
      left = Math.max(12, rect.right - panelRect.width);
    }
    if (top + panelRect.height > window.innerHeight - 8) {
      top = Math.max(8, rect.top - panelRect.height - 8);
    }
    panelRef.current.style.top = `${top}px`;
    panelRef.current.style.left = `${left}px`;
  }, [open]);

  useLayoutEffect(() => {
    if (open) positionPanel();
  }, [open, positionPanel]);

  function selectTheme(next: Theme) {
    try {
      setTheme(next);
      setError("");
      setOpen(false);
      triggerRef.current?.focus();
    } catch (selectionError) {
      setError(selectionError instanceof Error ? selectionError.message : "The theme could not be saved.");
    }
  }

  return (
    <div className="theme-selector">
      <button
        ref={triggerRef}
        type="button"
        className="theme-selector-trigger"
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-label={`${label}: ${currentDefinition.label}`}
        onClick={() => {
          setError("");
          setOpen((prev) => !prev);
        }}
      >
        <span className="theme-selector-icon" aria-hidden="true">
          <Palette size={16} />
        </span>
        <span className="theme-selector-label">{currentDefinition.label}</span>
        <span className="theme-selector-current-dot" aria-hidden="true" />
      </button>

      {open && (
        <div
          ref={panelRef}
          className="theme-selector-panel"
          role="dialog"
          aria-label={label}
        >
          <div className="theme-selector-panel-head">
            <span className="theme-selector-panel-title">{label}</span>
            <button
              type="button"
              className="theme-selector-close"
              aria-label="Close theme selector"
              onClick={() => setOpen(false)}
            >
              <X size={16} aria-hidden="true" />
            </button>
          </div>
          <div className="theme-selector-grid">
            {availableThemes.map((themeId) => {
              const definition = getThemeDefinition(themeId);
              const selected = themeId === theme;
              return (
                <button
                  key={themeId}
                  type="button"
                  aria-pressed={selected}
                  aria-label={selected ? `${definition.label}, selected` : definition.label}
                  className={`theme-selector-option${selected ? " theme-selector-option--selected" : ""}`}
                  onClick={() => selectTheme(themeId)}
                >
                  <div className="theme-selector-preview">
                    {[definition.tokens.preview1, definition.tokens.preview2, definition.tokens.preview3, definition.tokens.preview4].map((color, index) => (
                      <span
                        key={index}
                        className="theme-selector-dot"
                        style={{ backgroundColor: color }}
                        aria-hidden="true"
                      />
                    ))}
                  </div>
                  <div className="theme-selector-info">
                    <span className="theme-selector-name">{definition.label}</span>
                    <span className="theme-selector-description">{definition.description}</span>
                  </div>
                  {selected && (
                    <span className="theme-selector-selected" aria-hidden="true">
                      <Check size={14} />
                    </span>
                  )}
                </button>
              );
            })}
          </div>
          {error && <p className="theme-selector-error" role="alert">{error}</p>}
          <p className="theme-selector-footer">
            Instant preview — your choice is saved and remembered on your next visit.
          </p>
        </div>
      )}
    </div>
  );
}
