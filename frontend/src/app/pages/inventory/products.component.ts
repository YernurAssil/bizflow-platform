import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { Subject, debounceTime } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { ImportDialogComponent, ImportDialogData } from '../../shared/import-dialog';
import { AuthService } from '../../core/auth.service';
import { Category, Page, Product } from '../../core/models';
import { prompt } from '../../shared/dialogs';
import { SHARED_PIPES } from '../../shared/pipes';
import { TranslatePipe } from '../../core/preferences';

@Component({
    imports: [TranslatePipe, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatSlideToggleModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ data.product ? 'Товар ' + data.product.sku : 'Новый товар' }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field><mat-label>{{ 'Артикул' | t }}</mat-label><input matInput formControlName="sku" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Штрихкод' | t }}</mat-label><input matInput formControlName="barcode" /></mat-form-field>
        <mat-form-field style="grid-column: 1 / -1"><mat-label>{{ 'Наименование' | t }}</mat-label><input matInput formControlName="name" /></mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Категория' | t }}</mat-label>
          <mat-select formControlName="categoryId">
            <mat-option [value]="null">—</mat-option>
            @for (c of data.categories; track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Единица измерения' | t }}</mat-label>
          <mat-select formControlName="unit">
            @for (u of units; track u) { <mat-option [value]="u">{{ u }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field><mat-label>{{ 'Закупочная цена (себестоимость), ₸' | t }}</mat-label><input matInput type="number" formControlName="purchasePrice" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Цена продажи (с НДС), ₸' | t }}</mat-label><input matInput type="number" formControlName="salePrice" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Минимальный остаток' | t }}</mat-label><input matInput type="number" formControlName="minStock" /></mat-form-field>
        <mat-slide-toggle formControlName="active">{{ 'Активен (доступен для продажи)' | t }}</mat-slide-toggle>
        <mat-form-field style="grid-column: 1 / -1"><mat-label>{{ 'Описание' | t }}</mat-label><textarea matInput rows="2" formControlName="description"></textarea></mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">{{ 'Сохранить' | t }}</button>
    </mat-dialog-actions>`
})
export class ProductDialogComponent {
  readonly data = inject<{ product: Product | null; categories: Category[] }>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<ProductDialogComponent>);
  private readonly api = inject(ApiService);
  readonly units = ['шт', 'кг', 'л', 'м', 'упак', 'компл', 'усл'];
  private readonly p = this.data.product;
  readonly form = inject(FormBuilder).nonNullable.group({
    sku: [this.p?.sku ?? '', [Validators.required, Validators.maxLength(50)]],
    barcode: [this.p?.barcode ?? ''],
    name: [this.p?.name ?? '', [Validators.required, Validators.maxLength(200)]],
    categoryId: [this.p?.categoryId ?? null as number | null],
    unit: [this.p?.unit ?? 'шт', Validators.required],
    purchasePrice: [Number(this.p?.purchasePrice ?? 0), [Validators.required, Validators.min(0)]],
    salePrice: [Number(this.p?.salePrice ?? 0), [Validators.required, Validators.min(0)]],
    minStock: [Number(this.p?.minStock ?? 0), [Validators.required, Validators.min(0)]],
    active: [this.p?.active ?? true],
    description: [this.p?.description ?? '']
  });

  save(): void {
    const body = this.form.getRawValue();
    const req = this.p ? this.api.put<Product>(`/products/${this.p.id}`, body) : this.api.post<Product>('/products', body);
    req.subscribe({ next: r => { this.api.ok('Товар сохранён'); this.ref.close(r); }, error: this.api.fail });
  }
}

@Component({
    selector: 'app-products',
    imports: [FormsModule, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatInputModule, MatSelectModule,
        MatButtonModule, MatIconModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Номенклатура' | t }}</h1>
        @if (auth.has('INVENTORY_WRITE')) {
          <button mat-stroked-button (click)="importCsv()"><mat-icon>upload_file</mat-icon> {{ 'Импорт' | t }}</button>
          <button mat-stroked-button (click)="addCategory()"><mat-icon>create_new_folder</mat-icon> {{ 'Категория' | t }}</button>
          <button mat-flat-button color="primary" (click)="edit(null)"><mat-icon>add</mat-icon> {{ 'Товар' | t }}</button>
        }
      </div>
      <div class="card">
        <div class="filters">
          <mat-form-field>
            <mat-label>{{ 'Поиск' | t }}</mat-label>
            <input matInput [(ngModel)]="q" (ngModelChange)="search$.next()" [placeholder]="'Артикул, наименование, штрихкод' | t" />
            <mat-icon matSuffix>search</mat-icon>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Категория' | t }}</mat-label>
            <mat-select [(ngModel)]="categoryId" (selectionChange)="reload()">
              <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
              @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="sku"><th mat-header-cell *matHeaderCellDef>{{ 'Артикул' | t }}</th>
            <td mat-cell *matCellDef="let p" class="mono">{{ p.sku }}</td></ng-container>
          <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>{{ 'Наименование' | t }}</th>
            <td mat-cell *matCellDef="let p">{{ p.name }} @if (!p.active) { <span class="chip">{{ 'неактивен' | t }}</span> }<div class="muted small">{{ p.categoryName }}</div></td></ng-container>
          <ng-container matColumnDef="cost"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Себестоимость' | t }}</th>
            <td mat-cell *matCellDef="let p" class="num">{{ p.purchasePrice | money }}</td></ng-container>
          <ng-container matColumnDef="price"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Цена' | t }}</th>
            <td mat-cell *matCellDef="let p" class="num"><b>{{ p.salePrice | money }}</b></td></ng-container>
          <ng-container matColumnDef="margin"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Наценка' | t }}</th>
            <td mat-cell *matCellDef="let p" class="num">{{ markup(p) }}</td></ng-container>
          <ng-container matColumnDef="stock"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Остаток / доступно' | t }}</th>
            <td mat-cell *matCellDef="let p" class="num">
              <span [class]="p.lowStock ? 'chip bad' : 'chip'">{{ p.totalQuantity | num }} / {{ p.available | num }} {{ p.unit }}</span>
              <div class="muted small">мин. {{ p.minStock | num }}</div></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" (click)="auth.has('INVENTORY_WRITE') && edit(row)"></tr>
        </table>
        <mat-paginator [length]="total()" [pageSize]="size" [pageSizeOptions]="[20, 50, 100]" (page)="onPage($event)" />
      </div>
    </div>`
})
export class ProductsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly cols = ['sku', 'name', 'cost', 'price', 'margin', 'stock'];
  readonly rows = signal<Product[]>([]);
  readonly total = signal(0);
  readonly categories = signal<Category[]>([]);
  readonly search$ = new Subject<void>();
  q = '';
  categoryId: number | null = null;
  page = 0;
  size = 50;

  ngOnInit(): void {
    this.search$.pipe(debounceTime(300)).subscribe(() => { this.page = 0; this.reload(); });
    this.loadCategories();
    this.reload();
  }

  loadCategories(): void {
    this.api.get<Category[]>('/products/categories').subscribe(c => this.categories.set(c));
  }

  reload(): void {
    this.api.get<Page<Product>>('/products', { q: this.q, categoryId: this.categoryId, page: this.page, size: this.size })
      .subscribe({ next: p => { this.rows.set(p.content); this.total.set(p.totalElements); }, error: this.api.fail });
  }

  onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }

  markup(p: Product): string {
    const cost = Number(p.purchasePrice);
    return cost > 0 ? Math.round((Number(p.salePrice) / cost - 1) * 100) + '%' : '—';
  }

  edit(p: Product | null): void {
    this.dialog.open(ProductDialogComponent, { data: { product: p, categories: this.categories() } })
      .afterClosed().subscribe(r => r && this.reload());
  }

  addCategory(): void {
    prompt(this.dialog, { title: 'Новая категория', label: 'Название', required: true }).subscribe(name => {
      if (name) {
        this.api.post<Category>('/products/categories', { name }).subscribe({ next: () => this.loadCategories(), error: this.api.fail });
      }
    });
  }

  importCsv(): void {
    const data: ImportDialogData = {
      title: 'Импорт товаров', endpoint: '/products/import',
      columns: 'Артикул*, Наименование*, Категория, Ед. изм., Штрихкод, Цена закупки, Цена продажи*, Мин. остаток, Активен, Описание'
    };
    this.dialog.open(ImportDialogComponent, { data, autoFocus: false, width: '720px', maxWidth: '94vw' }).afterClosed().subscribe(() => this.reload());
  }
}
