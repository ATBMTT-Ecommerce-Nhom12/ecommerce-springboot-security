import axios from "axios";
import { API_BASE_URL } from "../config/axiosClient";

const chatClient = axios.create({ baseURL: API_BASE_URL });

class ChatBotService {
  async sendChatMessage(message) {
    const formData = new FormData();
    formData.set("message", message);
    return this.sendChatWithImage(formData);
  }

  async sendChatWithImage(formData) {
    if (!formData.has("message")) formData.set("message", "");

    const { data } = await chatClient.post("/chat_AI", formData);
    const reply = data?.data?.message ?? data?.message;
    return { reply: typeof reply === "string" && reply ? reply : "Bot không phản hồi" };
  }
}

export default new ChatBotService();
