"use client";
import { useEffect } from "react";
import { registrarVisto } from "@/lib/favoritos";

export function VistoRegistro({ id }: { id: number }) {
  useEffect(() => registrarVisto(id), [id]);
  return null;
}
