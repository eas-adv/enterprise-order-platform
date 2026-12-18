import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ApplicationShell } from './core/layout/application-shell/application-shell';

@Component({
  imports: [ApplicationShell, RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
})
export class App {}
