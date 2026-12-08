import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { SystemStatusView } from './SystemStatus.jsx';

test('SystemStatusView renders safe operational statuses without internal DB metadata', () => {
  const upHtml = renderToStaticMarkup(
    React.createElement(SystemStatusView, {
      health: {
        status: 'UP',
        service: 'ecommerce-backend',
        message: 'Backend API is running and database is operational.',
        database: {
          status: 'UP',
        },
      },
      loading: false,
      error: '',
      onRefresh: () => {},
    })
  );

  assert.match(upHtml, /System Health &amp; Connectivity/);
  assert.match(upHtml, /Spring Boot Backend/);
  assert.match(upHtml, /Database Service/);
  assert.match(upHtml, /Database connectivity probe succeeded/);
  assert.match(upHtml, /Protected on public endpoint/);
  assert.doesNotMatch(upHtml, /JDBC Target|jdbc:|neondb|localhost/i);

  const degradedHtml = renderToStaticMarkup(
    React.createElement(SystemStatusView, {
      health: {
        status: 'DEGRADED',
        service: 'ecommerce-backend',
        message: 'Backend API is running, but the database is currently unreachable.',
        database: {
          status: 'DOWN',
        },
      },
      loading: false,
      error: '',
      onRefresh: () => {},
    })
  );

  assert.match(degradedHtml, /DEGRADED/);
  assert.match(degradedHtml, /DOWN/);
  assert.match(degradedHtml, /Database is currently unreachable/);
});
