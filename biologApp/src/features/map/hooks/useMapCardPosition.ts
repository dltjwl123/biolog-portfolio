import type { Coord, NaverMapViewRef } from "@mj-studio/react-native-naver-map";
import { useCallback, useEffect, useRef, useState, type RefObject } from "react";
import { Animated } from "react-native";

interface MapCardSelection extends Coord {
  observationId: string;
}

interface MapCardPosition {
  selection: MapCardSelection;
  observationId: string;
}

interface MapCardPositionState {
  position: MapCardPosition | null;
  translation: Animated.ValueXY;
  updatePosition: () => void;
}

export function useMapCardPosition(
  mapRef: RefObject<NaverMapViewRef | null>,
  selection: MapCardSelection | null,
): MapCardPositionState {
  const [position, setPosition] = useState<MapCardPosition | null>(null);
  const [translation] = useState<Animated.ValueXY>((): Animated.ValueXY => new Animated.ValueXY());
  const selectionRef = useRef<MapCardSelection | null>(null);
  const versionRef = useRef<number>(0);
  const pendingRef = useRef<boolean>(false);
  const projectingRef = useRef<boolean>(false);

  const updatePosition = useCallback((): void => {
    pendingRef.current = true;
    if (projectingRef.current) {
      return;
    }

    projectingRef.current = true;
    const project = async (): Promise<void> => {
      try {
        while (pendingRef.current) {
          pendingRef.current = false;
          const selected: MapCardSelection | null = selectionRef.current;
          const map: NaverMapViewRef | null = mapRef.current;
          const version: number = versionRef.current;
          if (!selected || !map) {
            continue;
          }

          try {
            const result: Awaited<ReturnType<NaverMapViewRef["coordinateToScreen"]>> =
              await map.coordinateToScreen(selected);
            if (version === versionRef.current) {
              if (result.isValid) {
                // Camera events queue another projection without discarding this frame.
                // Only changing/closing the selection invalidates a pending result.
                translation.setValue({ x: result.screenX, y: result.screenY });
                setPosition((current: MapCardPosition | null): MapCardPosition =>
                  current?.selection === selected ? current : {
                    selection: selected,
                    observationId: selected.observationId,
                  });
              } else {
                setPosition(null);
              }
            }
          } catch {
            if (version === versionRef.current) {
              setPosition(null);
            }
          }
        }
      } finally {
        projectingRef.current = false;
      }
    };

    void project();
  }, [mapRef, translation]);

  useEffect((): (() => void) => {
    selectionRef.current = selection;
    updatePosition();

    return (): void => {
      selectionRef.current = null;
      pendingRef.current = false;
      versionRef.current += 1;
    };
  }, [selection, updatePosition]);

  return {
    position: position?.selection === selection ? position : null,
    translation,
    updatePosition,
  };
}
