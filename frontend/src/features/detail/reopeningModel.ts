import type {Row} from '../../lib/rows.ts';
import {list, number, text} from '../../lib/rows.ts';

export const reopeningAnchor = (id: number) => 'continuidad-reapertura-' + id;
export const pendingReopenings = (req: Row) => list(req, 'reopenings').filter(p => text(p, 'state') === 'PENDIENTE');
export const reopeningCase = (req: Row, petition: Row) =>
  list(req, 'case_rows').find(c => number(c, 'id') === number(petition, 'case_id'));
