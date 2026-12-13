import { notFound } from "next/navigation";
import { ChatExperience } from "@/components/chat/chat-experience";

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-5][0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export default async function ConversationPage({
  params,
}: {
  params: Promise<{ conversationId: string }>;
}) {
  const { conversationId } = await params;
  let normalizedId = conversationId;
  if (normalizedId.startsWith("web-")) {
    normalizedId = normalizedId.slice(4);
  }
  if (!uuidPattern.test(normalizedId)) notFound();
  return <ChatExperience conversationId={normalizedId} />;
}
