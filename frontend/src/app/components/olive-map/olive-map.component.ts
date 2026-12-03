import {
  AfterViewInit,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  ViewChild,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import * as L from 'leaflet';

export interface MapMarkerItem {
  id: string;
  title: string;
  subtitle?: string;
  details?: string[];
  longitude: number;
  latitude: number;
  tone?: 'green' | 'amber' | 'red' | 'blue';
}

export interface MapCoords {
  longitude: number;
  latitude: number;
}

@Component({
  selector: 'app-olive-map',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="olive-map-shell">
      <div #mapHost class="olive-map-canvas" [style.height]="height"></div>
      @if (interactivePick) {
        <div class="map-pick-hint">
          Cliquez sur la carte pour positionner le marqueur
        </div>
      }
    </div>
  `,
  styles: [`
    .olive-map-shell {
      position: relative;
      width: 100%;
      border-radius: 18px;
      overflow: hidden;
      border: 1px solid rgba(255, 255, 255, 0.16);
      box-shadow: 0 12px 30px rgba(0, 0, 0, 0.45);
    }
    .olive-map-canvas {
      width: 100%;
      min-height: 280px;
      background: #0d1a10;
      z-index: 1;
    }
    .map-pick-hint {
      position: absolute;
      bottom: 12px;
      left: 12px;
      z-index: 500;
      background: rgba(12, 24, 15, 0.88);
      backdrop-filter: blur(10px);
      color: #a6f376;
      border: 1px solid rgba(120, 214, 60, 0.35);
      padding: 6px 12px;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;
      pointer-events: none;
    }
  `],
})
export class OliveMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @ViewChild('mapHost', { static: true }) mapHost!: ElementRef<HTMLDivElement>;

  @Input() markers: MapMarkerItem[] = [];
  @Input() centerLat = 34.74;
  @Input() centerLng = 10.76;
  @Input() zoom = 9;
  @Input() height = '360px';
  @Input() radiusKm: number | null = null;
  @Input() interactivePick = false;
  @Input() pickedLat: number | null = null;
  @Input() pickedLng: number | null = null;

  @Output() locationPicked = new EventEmitter<MapCoords>();
  @Output() markerSelected = new EventEmitter<MapMarkerItem>();

  private map?: L.Map;
  private markersLayer?: L.LayerGroup;
  private radiusLayer?: L.LayerGroup;
  private pickLayer?: L.LayerGroup;

  ngAfterViewInit(): void {
    this.initMap();
    this.syncLayers();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.map) return;
    if (changes['markers'] || changes['radiusKm'] || changes['centerLat'] || changes['centerLng'] || changes['pickedLat'] || changes['pickedLng']) {
      this.syncLayers();
    }
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  private initMap(): void {
    this.map = L.map(this.mapHost.nativeElement, {
      center: [this.centerLat, this.centerLng],
      zoom: this.zoom,
      zoomControl: true,
    });

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap',
      maxZoom: 19,
    }).addTo(this.map);

    this.radiusLayer = L.layerGroup().addTo(this.map);
    this.markersLayer = L.layerGroup().addTo(this.map);
    this.pickLayer = L.layerGroup().addTo(this.map);

    this.map.on('click', (e: L.LeafletMouseEvent) => {
      if (!this.interactivePick) return;
      const lng = Number(e.latlng.lng.toFixed(5));
      const lat = Number(e.latlng.lat.toFixed(5));
      this.locationPicked.emit({ longitude: lng, latitude: lat });
    });

    // Ensure proper sizing inside flex/grid containers
    setTimeout(() => this.map?.invalidateSize(), 120);
  }

  private syncLayers(): void {
    if (!this.map || !this.markersLayer || !this.radiusLayer || !this.pickLayer) return;

    this.markersLayer.clearLayers();
    this.radiusLayer.clearLayers();
    this.pickLayer.clearLayers();

    if (this.radiusKm && this.radiusKm > 0) {
      L.circle([this.centerLat, this.centerLng], {
        radius: this.radiusKm * 1000,
        color: '#78d63c',
        weight: 2,
        fillColor: '#78d63c',
        fillOpacity: 0.08,
      }).addTo(this.radiusLayer);

      L.circleMarker([this.centerLat, this.centerLng], {
        radius: 5,
        color: '#ffffff',
        weight: 2,
        fillColor: '#78d63c',
        fillOpacity: 1,
      })
        .bindPopup('<strong>Centre de recherche</strong>')
        .addTo(this.radiusLayer);
    }

    const bounds: L.LatLngExpression[] = [];

    for (const item of this.markers) {
      if (item.latitude == null || item.longitude == null) continue;
      const pos: L.LatLngExpression = [item.latitude, item.longitude];
      bounds.push(pos);

      const marker = L.marker(pos, { icon: this.createPinIcon(item.tone ?? 'green') });
      const lines = [
        `<div style="font-family:system-ui;min-width:170px;">`,
        `<strong style="font-size:13px;color:#111c13;">${this.escapeHtml(item.title)}</strong>`,
      ];
      if (item.subtitle) {
        lines.push(`<div style="font-size:11px;color:#3d5a42;font-weight:700;margin-top:2px;">${this.escapeHtml(item.subtitle)}</div>`);
      }
      if (item.details?.length) {
        for (const d of item.details) {
          lines.push(`<div style="font-size:12px;color:#333;margin-top:3px;">${this.escapeHtml(d)}</div>`);
        }
      }
      lines.push(`<div style="font-size:11px;color:#666;margin-top:4px;">${item.longitude}, ${item.latitude}</div>`);
      lines.push(`</div>`);

      marker.bindPopup(lines.join(''));
      marker.on('click', () => this.markerSelected.emit(item));
      marker.addTo(this.markersLayer);
    }

    if (this.pickedLat != null && this.pickedLng != null) {
      const pickedPos: L.LatLngExpression = [this.pickedLat, this.pickedLng];
      L.marker(pickedPos, { icon: this.createPinIcon('blue') })
        .bindPopup(`<strong>Position sélectionnée</strong><br>${this.pickedLng}, ${this.pickedLat}`)
        .addTo(this.pickLayer);
      bounds.push(pickedPos);
    }

    if (bounds.length > 0 && !this.radiusKm) {
      if (bounds.length === 1) {
        this.map.setView(bounds[0], 12);
      } else {
        this.map.fitBounds(L.latLngBounds(bounds), { padding: [36, 36], maxZoom: 13 });
      }
    } else if (this.radiusKm) {
      this.map.setView([this.centerLat, this.centerLng], this.zoomForRadius(this.radiusKm));
    }
  }

  private zoomForRadius(km: number): number {
    if (km <= 10) return 12;
    if (km <= 30) return 10;
    if (km <= 80) return 9;
    if (km <= 200) return 8;
    return 7;
  }

  private createPinIcon(tone: 'green' | 'amber' | 'red' | 'blue'): L.DivIcon {
    const colors: Record<string, string> = {
      green: '#5bc226',
      amber: '#e5a93c',
      red: '#ea5445',
      blue: '#3898ec',
    };
    const fill = colors[tone] ?? '#5bc226';
    return L.divIcon({
      className: 'olive-pin-icon',
      html: `<div style="width:22px;height:22px;border-radius:50% 50% 50% 0;transform:rotate(-45deg);background:${fill};border:2.5px solid #ffffff;box-shadow:0 3px 10px rgba(0,0,0,0.45);"></div>`,
      iconSize: [22, 22],
      iconAnchor: [11, 22],
      popupAnchor: [0, -20],
    });
  }

  private escapeHtml(val: string): string {
    return val
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }
}
