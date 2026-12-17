import { Routes } from '@angular/router';
import { AiChatGuard } from './guards/ai-chat.guard';
import { AiChatPageComponent } from './pages/ai-chat-page/ai-chat-page.component';

export const AI_CHAT_ROUTES: Routes = [
  {
    path: '',
    component: AiChatPageComponent,
    canActivate: [AiChatGuard],
  },
];
